package com.mimo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.common.BusinessException;
import com.mimo.common.ResultCode;
import com.mimo.dto.IssueDTO;
import com.mimo.dto.WorkflowDTO.*;
import com.mimo.entity.BoardColumn;
import com.mimo.entity.Attachment;
import com.mimo.entity.Issue;
import com.mimo.entity.Project;
import com.mimo.entity.TeamMember;
import com.mimo.entity.User;
import com.mimo.entity.Workflow;
import com.mimo.util.BoardColumnRules;
import com.mimo.mapper.BoardColumnMapper;
import com.mimo.entity.Comment;
import com.mimo.mapper.AttachmentMapper;
import com.mimo.mapper.CommentMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserMapper;
import com.mimo.mapper.WorkflowMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 工作流引擎服务 — CRUD + 状态机验证
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class WorkflowService {

    private final WorkflowMapper workflowMapper;
    private final BoardColumnMapper boardColumnMapper;
    private final ProjectMapper projectMapper;
    private final TeamMemberMapper teamMemberMapper;
    private final UserMapper userMapper;
    private final IssueMapper issueMapper;
    private final CommentMapper commentMapper;
    private final AttachmentMapper attachmentMapper;
    private final AccessControlService accessControlService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 前提条件：验收标准必须全部勾完（v2.22.0） */
    public static final String PREREQUISITE_ACCEPTANCE_DONE = "ACCEPTANCE_DONE";
    /** 前提条件：工作项下至少有一条评论（v2.22.13） */
    public static final String PREREQUISITE_HAS_COMMENT = "HAS_COMMENT";
    /** 前提条件：子工作项全部完成；一个子工作项都没有则不拦（v2.22.13） */
    public static final String PREREQUISITE_CHILDREN_DONE = "CHILDREN_DONE";
    /**
     * 前提条件：已到截止日期（v2.22.18）。
     *
     * <p>没有截止日期时**拦**——这条和上面三条的口径不一样，是有意的，见
     * {@link #checkPrerequisites} 里的注释。</p>
     */
    public static final String PREREQUISITE_DUE_DATE_REACHED = "DUE_DATE_REACHED";
    /** 前提条件：至少有一个附件（v2.22.18） */
    public static final String PREREQUISITE_HAS_ATTACHMENT = "HAS_ATTACHMENT";

    /**
     * 认识的前提条件（保存时按这个白名单校验）。
     *
     * <p>v2.22.18 之前这里没有白名单：配了不认识的字符串，后端 `log.warn` 一声就算了，
     * 而界面照样显示"这一步有前提"、锁图标也照挂——用户以为配上了，其实什么都没拦
     * （BUG-186）。现在保存时就拒，别让"配了不生效"进到配置里。</p>
     */
    public static final List<String> KNOWN_PREREQUISITES = Collections.unmodifiableList(Arrays.asList(
            PREREQUISITE_ACCEPTANCE_DONE, PREREQUISITE_HAS_COMMENT, PREREQUISITE_CHILDREN_DONE,
            PREREQUISITE_DUE_DATE_REACHED, PREREQUISITE_HAS_ATTACHMENT));

    /** 认识的「谁可以做」条件（同样在保存时校验，理由同上） */
    public static final List<String> KNOWN_CONDITIONS =
            Collections.unmodifiableList(Arrays.asList("ROLE_ADMIN", "ASSIGNEE", "REPORTER"));

    // ========== CRUD ==========

    /** 默认自动生成的类型（与前端类型选择器一致） */
    private static final List<String> DEFAULT_ISSUE_TYPES = Arrays.asList("STORY", "TASK", "BUG");

    /** 获取项目的所有工作流；项目还没有任何工作流时，按看板列自动生成默认配置 */
    @Transactional
    public List<WorkflowVO> listByProject(Long projectId, Long userId) {
        ensureDefaultWorkflows(projectId, userId);
        List<Workflow> workflows = workflowMapper.selectList(
                new LambdaQueryWrapper<Workflow>().eq(Workflow::getProjectId, projectId));
        return workflows.stream().map(this::toVO).collect(Collectors.toList());
    }

    /**
     * 项目缺少工作流时，按看板列自动生成默认工作流（幂等）。
     *
     * <p>默认采用 Scrum 模板（允许前进与回退），因此不会改变既有的拖拽行为；
     * 需要更严格约束时，可在设计器里切换 Kanban / Bug 模板或手工调整转换规则。</p>
     */
    @Transactional
    public void ensureDefaultWorkflows(Long projectId, Long userId) {
        List<BoardColumn> columns = boardColumnMapper.selectList(
                new LambdaQueryWrapper<BoardColumn>().eq(BoardColumn::getProjectId, projectId)
                        .orderByAsc(BoardColumn::getSortOrder));
        if (columns.isEmpty()) {
            // 没有看板列就没有状态可编排，等列建好后再生成
            return;
        }
        for (String issueType : DEFAULT_ISSUE_TYPES) {
            boolean exists = workflowMapper.exists(new LambdaQueryWrapper<Workflow>()
                    .eq(Workflow::getProjectId, projectId)
                    .eq(Workflow::getIssueType, issueType));
            if (exists) {
                continue;
            }
            Workflow wf = new Workflow();
            wf.setProjectId(projectId);
            wf.setIssueType(issueType);
            wf.setName("默认工作流（自动生成）");
            WorkflowConfig template = buildScrumTemplate(columns);
            fillNodeIdentity(template);   // 直接带上 nodeKey/坐标落库，省得每次读出再补
            wf.setConfig(writeConfig(template));
            wf.setIsActive(1);
            wf.setIsDefault(1);
            wf.setCreatedBy(userId);
            workflowMapper.insert(wf);
            log.info("自动生成默认工作流: projectId={}, issueType={}, workflowId={}",
                    projectId, issueType, wf.getId());
        }
    }

    /** 获取项目+类型的激活工作流 */
    public WorkflowVO getActiveWorkflow(Long projectId, String issueType) {
        Workflow wf = workflowMapper.selectOne(
                new LambdaQueryWrapper<Workflow>()
                        .eq(Workflow::getProjectId, projectId)
                        .eq(Workflow::getIssueType, issueType)
                        .eq(Workflow::getIsActive, 1));
        return wf != null ? toVO(wf) : null;
    }

    /** 创建或更新工作流 */
    @Transactional
    public WorkflowVO saveWorkflow(SaveWorkflowRequest request, Long userId) {
        WorkflowConfig config = request.getConfig();

        // ① 归一化：补 nodeKey、补画布坐标、把连线的 key 与 columnId 对齐
        normalizeConfig(config);
        // ② 自由节点投影成看板列（节点是流程状态，列是它站的地方）
        List<String> createdColumns = projectFreeNodes(request.getProjectId(), config);
        // ②' 设计器里勾的「终态」写回看板列：终态是列上的数据，不是列名里的字（v2.22.13，BUG-171）
        syncTerminalFlags(config);
        // ②'' 设计器里改的节点名字/颜色写回看板列（v2.22.26，BUG-199）：列是唯一存放处
        syncColumnIdentity(config);
        // ③ 校验（列属于项目、责任人存在、至少一个终态）
        validateConfig(request.getProjectId(), config);

        Workflow existing = workflowMapper.selectOne(
                new LambdaQueryWrapper<Workflow>()
                        .eq(Workflow::getProjectId, request.getProjectId())
                        .eq(Workflow::getIssueType, request.getIssueType()));

        String configJson = writeConfig(config);

        WorkflowVO vo;
        if (existing != null) {
            existing.setName(request.getName());
            existing.setConfig(configJson);
            existing.setIsActive(1);
            workflowMapper.updateById(existing);
            vo = toVO(existing);
        } else {
            Workflow wf = new Workflow();
            wf.setProjectId(request.getProjectId());
            wf.setIssueType(request.getIssueType());
            wf.setName(request.getName());
            wf.setConfig(configJson);
            wf.setIsActive(1);
            wf.setIsDefault(0);
            wf.setCreatedBy(userId);
            workflowMapper.insert(wf);
            vo = toVO(wf);
        }
        vo.setCreatedColumns(createdColumns);
        return vo;
    }

    /**
     * 归一化配置：给节点补稳定身份与坐标，并把连线两端的 nodeKey / columnId 互相补齐。
     *
     * <p>为什么要有 nodeKey：以前 node 只有 columnId，等于"节点不存在于流程里，只存在于看板上"，
     * 所以没法先设计流程再落列。补上身份后，同一份配置既能被画布按 key 连线，也能被看板按 columnId 判定。</p>
     */
    private void normalizeConfig(WorkflowConfig config) {
        if (config.getNodes() == null || config.getNodes().isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工作流至少需要一个节点");
        }
        Set<String> usedKeys = new LinkedHashSet<>();
        Map<Long, WorkflowNode> byColumn = new LinkedHashMap<>();
        int index = 0;
        for (WorkflowNode node : config.getNodes()) {
            String key = trimToNull(node.getNodeKey());
            if (key == null) {
                key = node.getColumnId() != null ? "col-" + node.getColumnId() : "n-" + shortId();
            }
            if (!usedKeys.add(key)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "节点标识重复：" + key);
            }
            node.setNodeKey(key);
            if (node.getX() == null || node.getY() == null) {
                // 没坐标就按顺序排一行，画布打开时不至于全叠在左上角
                node.setX(40 + index * 200);
                node.setY(80);
            }
            index++;
            if (node.getColumnId() != null) {
                byColumn.put(node.getColumnId(), node);
            }
        }

        if (config.getTransitions() == null) {
            config.setTransitions(new ArrayList<>());
            return;
        }
        Map<String, WorkflowNode> byKey = new LinkedHashMap<>();
        config.getNodes().forEach(n -> byKey.put(n.getNodeKey(), n));

        for (WorkflowTransition t : config.getTransitions()) {
            WorkflowNode from = resolveNode(t.getFromNodeKey(), t.getFromColumnId(), byKey, byColumn);
            WorkflowNode to = resolveNode(t.getToNodeKey(), t.getToColumnId(), byKey, byColumn);
            if (from == null || to == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "转换规则指向了不存在的节点（" + t.getFromNodeKey() + " → " + t.getToNodeKey() + "）");
            }
            t.setFromNodeKey(from.getNodeKey());
            t.setToNodeKey(to.getNodeKey());
            t.setFromColumnId(from.getColumnId());
            t.setToColumnId(to.getColumnId());
        }
    }

    /** 连线端点解析：优先 nodeKey，其次 columnId（兼容旧配置） */
    private WorkflowNode resolveNode(String nodeKey, Long columnId,
                                     Map<String, WorkflowNode> byKey, Map<Long, WorkflowNode> byColumn) {
        if (trimToNull(nodeKey) != null) {
            WorkflowNode node = byKey.get(nodeKey.trim());
            if (node != null) return node;
        }
        return columnId != null ? byColumn.get(columnId) : null;
    }

    /**
     * 自由节点投影：没有看板列的节点，保存时在项目里补一列。
     *
     * <p>为什么不是"允许节点没有列"：工作项的总得停在某一列上，界面才画得出来。
     * 让节点凭空存在、看板却看不见它，等于让界面撒谎。所以这里的做法是——
     * 你把流程画出来，缺的列我补上，然后**明确告诉你补了哪几列**。</p>
     *
     * @return 本次新建的列名（给前端提示用）
     */
    private List<String> projectFreeNodes(Long projectId, WorkflowConfig config) {
        List<String> created = new ArrayList<>();
        int nextSort = boardColumnMapper.selectList(
                        new LambdaQueryWrapper<BoardColumn>().eq(BoardColumn::getProjectId, projectId))
                .stream()
                .map(BoardColumn::getSortOrder)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0) + 1;

        for (WorkflowNode node : config.getNodes()) {
            if (node.getColumnId() != null) continue;
            String name = trimToNull(node.getName());
            if (name == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "新增的节点需要填名字（它要成为看板上的一列）");
            }
            BoardColumn column = new BoardColumn();
            column.setProjectId(projectId);
            column.setName(name);
            column.setColor(trimToNull(node.getColor()) != null ? node.getColor() : "#909399");
            column.setSortOrder(nextSort++);
            column.setIsTerminal(node.getIsTerminal() != null
                    ? (node.getIsTerminal() ? 1 : 0)
                    : (BoardColumnRules.isTerminalName(name) ? 1 : 0));
            boardColumnMapper.insert(column);
            node.setColumnId(column.getId());
            created.add(name);
            log.info("工作流节点投影为看板列: projectId={}, nodeKey={}, columnId={}, name={}",
                    projectId, node.getNodeKey(), column.getId(), name);
        }
        return created;
    }

    /**
     * 把设计器里勾的「终态」写回看板列（v2.22.13）。
     *
     * <p>为什么必须写回：终态判定只有一个来源（{@code BoardColumnRules.isTerminal}，看列上的
     * {@code is_terminal}）。设计器里勾了终态却只存在工作流 JSON 里，看板拖拽与统计还是按旧口径走，
     * 就成了"设计器说要、看板说不要"的两套事实。所以保存工作流时顺手把列标记对齐。</p>
     *
     * <p>节点没勾（null）就不动——"没表态"不等于"不是终态"。</p>
     */
    private void syncTerminalFlags(WorkflowConfig config) {
        if (config == null || config.getNodes() == null) return;
        for (WorkflowNode node : config.getNodes()) {
            if (node.getColumnId() == null || node.getIsTerminal() == null) continue;
            BoardColumn column = boardColumnMapper.selectById(node.getColumnId());
            if (column == null) continue;
            int want = node.getIsTerminal() ? 1 : 0;
            if (column.getIsTerminal() != null && column.getIsTerminal() == want) continue;
            column.setIsTerminal(want);
            boardColumnMapper.updateById(column);
            log.info("同步终态标记到看板列: columnId={}, name={}, isTerminal={}",
                    column.getId(), column.getName(), want);
        }
    }

    private String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    /**
     * 写侧对齐：设计器里改了节点的名字/颜色，写回它绑定的看板列（v2.22.26，BUG-199）。
     *
     * <p>和 {@link #syncTerminalFlags} 是同一个道理：列是唯一存放处，设计器只是它的编辑界面。
     * 反过来（列改名）不用在这里处理——读侧 {@link #overlayColumnIdentity} 已经保证
     * 设计器永远显示列上的名字，所以两边不会分叉。</p>
     */
    private void syncColumnIdentity(WorkflowConfig config) {
        if (config == null || config.getNodes() == null) return;
        for (WorkflowNode node : config.getNodes()) {
            if (node.getColumnId() == null) continue;
            BoardColumn column = boardColumnMapper.selectById(node.getColumnId());
            if (column == null) continue;
            boolean dirty = false;
            String wantName = trimToNull(node.getName());
            if (wantName != null && !wantName.equals(column.getName())) {
                column.setName(wantName);
                dirty = true;
            }
            String wantColor = trimToNull(node.getColor());
            if (wantColor != null && !wantColor.equals(column.getColor())) {
                column.setColor(wantColor);
                dirty = true;
            }
            if (dirty) {
                boardColumnMapper.updateById(column);
                log.info("同步节点名字/颜色到看板列: columnId={}, name={}, color={}",
                        column.getId(), column.getName(), column.getColor());
            }
        }
    }

    /**
     * 新列自动接入项目里所有**在用**工作流（v2.22.26，BUG-200）。
     *
     * <p>实测出来的坑：在看板上新建一列，工作流里不会长出对应节点，于是这列**永远拖不进卡**——
     * 拖一下就报「工作流不允许从「进行中」转换到「新列」」。列在界面上看起来跟别的列一样，
     * 实际是个死胡同，而且不给任何提示。</p>
     *
     * <p>接入规则（保守但可用）：非终态列 → 新列（都能流进来），新列 → 终态列（能流出去）。
     * 不碰别的连线，也不改节点顺序，用户之后可以在设计器里随便调整。</p>
     */
    @Transactional
    public void attachColumnToWorkflows(Long projectId, BoardColumn column) {
        if (projectId == null || column == null || column.getId() == null) return;
        List<Workflow> workflows = workflowMapper.selectList(
                new LambdaQueryWrapper<Workflow>()
                        .eq(Workflow::getProjectId, projectId)
                        .eq(Workflow::getIsActive, 1));
        if (workflows.isEmpty()) return;   // 还没工作流：ensureDefaultWorkflows 会按列生成
        List<BoardColumn> columns = boardColumnMapper.selectList(
                new LambdaQueryWrapper<BoardColumn>()
                        .eq(BoardColumn::getProjectId, projectId)
                        .orderByAsc(BoardColumn::getSortOrder));

        for (Workflow wf : workflows) {
            WorkflowConfig config;
            try {
                config = objectMapper.readValue(wf.getConfig(), WorkflowConfig.class);
            } catch (Exception e) {
                log.warn("工作流配置解析失败，跳过接入: workflowId={}, {}", wf.getId(), e.getMessage());
                continue;
            }
            if (config.getNodes() == null) config.setNodes(new ArrayList<>());
            boolean already = config.getNodes().stream()
                    .anyMatch(n -> Objects.equals(n.getColumnId(), column.getId()));
            if (already) continue;

            WorkflowNode node = new WorkflowNode();
            node.setNodeKey("col-" + column.getId());
            node.setColumnId(column.getId());
            node.setName(column.getName());
            node.setColor(column.getColor());
            node.setIsTerminal(column.getIsTerminal() != null && column.getIsTerminal() == 1);
            int maxX = config.getNodes().stream()
                    .map(WorkflowNode::getX).filter(Objects::nonNull)
                    .mapToInt(Integer::intValue).max().orElse(40);
            node.setX(maxX + 200);
            node.setY(80);
            config.getNodes().add(node);

            if (config.getTransitions() == null) config.setTransitions(new ArrayList<>());
            int added = 0;
            for (BoardColumn other : columns) {
                if (Objects.equals(other.getId(), column.getId())) continue;
                if (BoardColumnRules.isTerminal(other)) {
                    // 终态列：只给"流进去"的边（做完了就别直接再流回中途列）
                    added += addTransitionIfAbsent(config, column.getId(), other.getId()) ? 1 : 0;
                } else {
                    // 非终态列：**双向**。只给单向的话，卡进了新列就回不去（实测 400：
                    // 「工作流不允许从「探针新列」转换到「进行中」」）——新列成了单行道。
                    added += addTransitionIfAbsent(config, other.getId(), column.getId()) ? 1 : 0;
                    added += addTransitionIfAbsent(config, column.getId(), other.getId()) ? 1 : 0;
                }
            }
            wf.setConfig(writeConfig(config));
            workflowMapper.updateById(wf);
            log.info("新看板列已接入工作流: workflowId={}, issueType={}, columnId={}, name={}, 新增连线 {} 条",
                    wf.getId(), wf.getIssueType(), column.getId(), column.getName(), added);
        }
    }

    /**
     * 哪些列没被接进工作流（v2.22.28，BUG-203）。
     *
     * <p>看板要能提前说一句"这一列任务卡进不来也出不去"，而不是等用户拖一下被 400 打回来。
     * 实测过的来源有两条：① v2.22.26 之前建的老列（那时建列不补节点）；
     * ② 在设计器里把某个节点删掉再保存——这是设计器的合法操作，留一个终态节点就能存下来。</p>
     *
     * @return columnId → 缺它的工作项类型列表（如 {@code ["TASK","BUG"]}）；全接上的列不在结果里
     */
    public Map<Long, List<String>> findColumnsMissingFromWorkflows(Long projectId, Collection<Long> columnIds) {
        Map<Long, List<String>> missing = new HashMap<>();
        if (projectId == null || columnIds == null || columnIds.isEmpty()) return missing;

        List<Workflow> workflows = workflowMapper.selectList(
                new LambdaQueryWrapper<Workflow>()
                        .eq(Workflow::getProjectId, projectId)
                        .eq(Workflow::getIsActive, 1));
        // 一个类型都没有工作流 = 后端放行所有转换，不算"没接入"
        for (Workflow wf : workflows) {
            WorkflowConfig config;
            try {
                config = objectMapper.readValue(wf.getConfig(), WorkflowConfig.class);
            } catch (Exception e) {
                log.warn("工作流配置解析失败，跳过缺口统计: workflowId={}, {}", wf.getId(), e.getMessage());
                continue;
            }
            Set<Long> inFlow = new HashSet<>();
            if (config.getNodes() != null) {
                config.getNodes().stream().map(WorkflowNode::getColumnId).filter(Objects::nonNull)
                        .forEach(inFlow::add);
            }
            for (Long columnId : columnIds) {
                if (inFlow.contains(columnId)) continue;
                List<String> types = missing.computeIfAbsent(columnId, k -> new ArrayList<>());
                if (!types.contains(wf.getIssueType())) types.add(wf.getIssueType());
            }
        }
        return missing;
    }

    /**
     * 删列时把节点和连线一起清掉（v2.22.26，BUG-201）。
     *
     * <p>以前只删 {@code board_columns} 那行，工作流 JSON 里还留着指向它的节点与连线：
     * 设计器画布上出现"点了没反应"的幽灵节点，而且配置里一直指向一个不存在的列。</p>
     *
     * <p>这里连**停用**的工作流一起清——停用的以后还会被启用，别把脏东西留在里面。</p>
     */
    @Transactional
    public void detachColumnFromWorkflows(Long projectId, Long columnId) {
        if (projectId == null || columnId == null) return;
        List<Workflow> workflows = workflowMapper.selectList(
                new LambdaQueryWrapper<Workflow>().eq(Workflow::getProjectId, projectId));
        for (Workflow wf : workflows) {
            WorkflowConfig config;
            try {
                config = objectMapper.readValue(wf.getConfig(), WorkflowConfig.class);
            } catch (Exception e) {
                log.warn("工作流配置解析失败，跳过清理: workflowId={}, {}", wf.getId(), e.getMessage());
                continue;
            }
            boolean changed = false;
            if (config.getNodes() != null) {
                changed = config.getNodes().removeIf(n -> Objects.equals(n.getColumnId(), columnId));
            }
            if (config.getTransitions() != null) {
                changed |= config.getTransitions().removeIf(t ->
                        Objects.equals(t.getFromColumnId(), columnId) || Objects.equals(t.getToColumnId(), columnId));
            }
            if (!changed) continue;
            wf.setConfig(writeConfig(config));
            workflowMapper.updateById(wf);
            log.info("删列后清理工作流残留: workflowId={}, columnId={}", wf.getId(), columnId);
        }
    }

    /** 加一条连线（已存在就不加）；两端同时写 columnId 与 nodeKey，省得再归一化 */
    private boolean addTransitionIfAbsent(WorkflowConfig config, Long fromColumnId, Long toColumnId) {
        boolean exists = config.getTransitions().stream().anyMatch(t ->
                Objects.equals(t.getFromColumnId(), fromColumnId) && Objects.equals(t.getToColumnId(), toColumnId));
        if (exists) return false;
        WorkflowTransition t = new WorkflowTransition();
        t.setFromColumnId(fromColumnId);
        t.setToColumnId(toColumnId);
        t.setFromNodeKey(nodeKeyOf(config, fromColumnId));
        t.setToNodeKey(nodeKeyOf(config, toColumnId));
        config.getTransitions().add(t);
        return true;
    }

    private String nodeKeyOf(WorkflowConfig config, Long columnId) {
        if (columnId == null || config.getNodes() == null) return null;
        return config.getNodes().stream()
                .filter(n -> Objects.equals(n.getColumnId(), columnId))
                .map(WorkflowNode::getNodeKey)
                .filter(Objects::nonNull)
                .findFirst().orElse(null);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 序列化工作流配置，失败时给出可读提示 */
    private String writeConfig(WorkflowConfig config) {
        try {
            return objectMapper.writeValueAsString(config);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工作流配置序列化失败: " + e.getMessage());
        }
    }

    /** 删除工作流 */
    @Transactional
    /** 工作流属于哪个项目（删除前校验归属用）。v2.22.30 / BUG-209 */
    public Long getProjectIdOf(Long workflowId) {
        Workflow workflow = workflowMapper.selectById(workflowId);
        if (workflow == null) throw new BusinessException(ResultCode.NOT_FOUND, "工作流不存在");
        return workflow.getProjectId();
    }

    public void deleteWorkflow(Long workflowId) {
        workflowMapper.deleteById(workflowId);
    }

    /** 应用预设模板 */
    @Transactional
    public WorkflowVO applyTemplate(Long projectId, String issueType, String templateName, Long userId) {
        List<BoardColumn> columns = boardColumnMapper.selectList(
                new LambdaQueryWrapper<BoardColumn>().eq(BoardColumn::getProjectId, projectId)
                        .orderByAsc(BoardColumn::getSortOrder));

        WorkflowConfig config = buildTemplateConfig(templateName, columns);
        if (config == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "未知模板: " + templateName);
        }

        SaveWorkflowRequest req = new SaveWorkflowRequest();
        req.setProjectId(projectId);
        req.setIssueType(issueType);
        req.setName(templateName + " 工作流");
        req.setConfig(config);
        return saveWorkflow(req, userId);
    }

    // ========== 状态机验证 ==========

    /**
     * 验证状态转换是否合法
     * @return true 如果转换允许；false 或抛异常如果不允许
     */
    public boolean validateTransition(Issue issue, Long fromColumnId, Long toColumnId, Long operatorId) {
        Long projectId = issue.getProjectId();
        String issueType = issue.getType();
        WorkflowVO wf = getActiveWorkflow(projectId, issueType);
        if (wf == null) {
            // 无工作流定义 → 允许所有转换（保持向后兼容）
            return true;
        }

        // 相同列 → 允许（仅调整排序）
        if (Objects.equals(fromColumnId, toColumnId)) {
            return true;
        }

        // 查找匹配的转换规则
        WorkflowTransition transition = wf.getConfig().getTransitions().stream()
                .filter(t -> Objects.equals(t.getFromColumnId(), fromColumnId)
                        && Objects.equals(t.getToColumnId(), toColumnId))
                .findFirst().orElse(null);

        if (transition == null) {
            String fromName = getColumnName(projectId, fromColumnId);
            String toName = getColumnName(projectId, toColumnId);
            // 目标列压根不在工作流里 → 说清楚怎么修（v2.22.26，BUG-200）。
            // 以前统一报「工作流不允许从 A 转换到 B」，用户会以为是自己权限或条件的问题，
            // 其实是这一列还没接进流程——新建列时最容易撞上。
            List<WorkflowNode> nodes = wf.getConfig() != null ? wf.getConfig().getNodes() : null;
            boolean toInWorkflow = nodes != null && nodes.stream()
                    .anyMatch(n -> Objects.equals(n.getColumnId(), toColumnId));
            boolean fromInWorkflow = nodes != null && nodes.stream()
                    .anyMatch(n -> Objects.equals(n.getColumnId(), fromColumnId));
            if (!toInWorkflow) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "「" + toName + "」这一列还没接入工作流：去「工作流设计器」给它加个节点和连线，"
                                + "或者把这一列删掉。");
            }
            if (!fromInWorkflow) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "「" + fromName + "」这一列不在工作流里，卡片卡在这儿推不动："
                                + "去「工作流设计器」把它接进流程。");
            }
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "工作流不允许从「" + fromName + "」转换到「" + toName + "」");
        }

        // 前提条件先看：它给出的原因最具体（"验收标准还有 2 项没勾完"比"你不满足条件"有用得多）
        String unmet = checkPrerequisites(transition.getPrerequisites(), issue);
        if (unmet != null) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "还不能进入「" + getColumnName(projectId, toColumnId) + "」：" + unmet);
        }

        if (transition.getConditions() != null && !transition.getConditions().isEmpty()
                && !matchesAnyCondition(transition.getConditions(), issue, operatorId)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "当前用户不满足该状态转换的条件");
        }

        // 节点责任人：这一步谁负责推进。项目管理员永远能推进（否则人一休假流程就卡死）
        WorkflowNode fromNode = findNode(wf, fromColumnId);
        if (fromNode != null && fromNode.getOwnerUserId() != null && operatorId != null
                && !Objects.equals(fromNode.getOwnerUserId(), operatorId)
                && !isProjectAdmin(projectId, operatorId)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "这一步由「" + displayName(fromNode.getOwnerUserId()) + "」负责，只有他或项目管理员能推进");
        }

        return true;
    }

    public boolean validateTransition(Long projectId, String issueType,
                                      Long fromColumnId, Long toColumnId) {
        Issue issue = new Issue();
        issue.setProjectId(projectId);
        issue.setType(issueType);
        return validateTransition(issue, fromColumnId, toColumnId, null);
    }

    /**
     * 获取当前状态下可用的转换列表
     *
     * <p>v2.19.6 起每条转换都带上「你现在能不能走这一步」和「不能走时卡在谁那里」：
     * 界面上要么给个能点的按钮，要么直接说清原因，而不是点了再被 403。</p>
     *
     * @param operatorId 当前登录用户；null 表示不做"人"的判定（内部调用/兼容旧调用方）
     * @param issueId    具体工作项；给了才算得出"验收标准还有几项没勾"这类前提，
     *                   不给就只能对"谁"下结论。空值不代表允许，只是无法提前判断。
     */
    public List<AvailableTransitionVO> getAvailableTransitions(Long projectId, String issueType,
                                                               Long currentColumnId, Long operatorId,
                                                               Long issueId) {
        WorkflowVO wf = getActiveWorkflow(projectId, issueType);
        if (wf == null) {
            // 无工作流 → 返回所有列作为可转移目标
            List<BoardColumn> columns = boardColumnMapper.selectList(
                    new LambdaQueryWrapper<BoardColumn>().eq(BoardColumn::getProjectId, projectId)
                            .orderByAsc(BoardColumn::getSortOrder));
            return columns.stream()
                    .filter(c -> !c.getId().equals(currentColumnId))
                    .map(c -> {
                        AvailableTransitionVO vo = new AvailableTransitionVO();
                        vo.setToColumnId(c.getId());
                        vo.setToColumnName(c.getName());
                        vo.setConditions(Collections.emptyList());
                        vo.setAllowed(Boolean.TRUE);
                        return vo;
                    })
                    .collect(Collectors.toList());
        }

        WorkflowNode fromNode = findNode(wf, currentColumnId);
        Long ownerId = fromNode != null ? fromNode.getOwnerUserId() : null;
        Issue issue = issueId != null ? issueMapper.selectById(issueId) : null;

        return wf.getConfig().getTransitions().stream()
                .filter(t -> Objects.equals(t.getFromColumnId(), currentColumnId))
                .map(t -> {
                    AvailableTransitionVO vo = new AvailableTransitionVO();
                    vo.setToColumnId(t.getToColumnId());
                    vo.setToColumnName(getColumnName(projectId, t.getToColumnId()));
                    vo.setConditions(t.getConditions());
                    vo.setPrerequisites(t.getPrerequisites());
                    vo.setFromOwnerId(ownerId);
                    vo.setFromOwnerName(ownerId != null ? displayName(ownerId) : null);

                    String blocked = blockedReason(t.getConditions(), t.getPrerequisites(),
                            issue, ownerId, projectId, operatorId);
                    vo.setAllowed(blocked == null);
                    vo.setReason(blocked);
                    return vo;
                })
                .collect(Collectors.toList());
    }

    /** 不带 issueId：只对"谁可以做"下结论 */
    public List<AvailableTransitionVO> getAvailableTransitions(Long projectId, String issueType,
                                                               Long currentColumnId, Long operatorId) {
        return getAvailableTransitions(projectId, issueType, currentColumnId, operatorId, null);
    }

    /** 不传 operatorId 的旧签名（内部/测试用）：只列规则，不做"人"的判定 */
    public List<AvailableTransitionVO> getAvailableTransitions(Long projectId, String issueType,
                                                               Long currentColumnId) {
        return getAvailableTransitions(projectId, issueType, currentColumnId, null, null);
    }

    /**
     * 这一步为什么推不动？能推（或者说不准）返回 null。
     *
     * <p>只下"确定"的结论：前提条件不满足（验收标准没勾完，有 issue 时才算得出）、
     * 责任人不是当前用户、或规则写着"仅管理员"而当前用户不是管理员。
     * 指派人 / 报告人这类条件需要具体工作项才判得准，这里不猜——真被拦下来时
     * {@link #validateTransition} 会给准确提示。</p>
     */
    private String blockedReason(List<String> conditions, List<String> prerequisites, Issue issue,
                                 Long ownerId, Long projectId, Long operatorId) {
        if (operatorId == null) return null;
        if (issue != null) {
            String unmet = checkPrerequisites(prerequisites, issue);
            if (unmet != null) return unmet;
        }
        if (ownerId != null && !Objects.equals(ownerId, operatorId) && !isProjectAdmin(projectId, operatorId)) {
            return "这一步由「" + displayName(ownerId) + "」负责";
        }
        if (conditions != null && !conditions.isEmpty()) {
            boolean adminOnly = conditions.stream()
                    .filter(Objects::nonNull)
                    .allMatch(c -> "ROLE_ADMIN".equalsIgnoreCase(c.trim()));
            if (adminOnly && !isProjectAdmin(projectId, operatorId)) {
                return "只有项目管理员能执行这一步";
            }
        }
        return null;
    }

    /**
     * 前提条件检查：全部满足才返回 null，否则返回一句人话原因。
     *
     * <p>关于 {@code ACCEPTANCE_DONE} 与"没有验收标准"的处理：一条都没写的工作项**不受限制**。
     * 否则所有不写验收标准的老任务会永远推不动，那不是严格，那是把流程变成死路。</p>
     *
     * <p>但 {@code DUE_DATE_REACHED} 是例外，而且是**有意的例外**：上面两条（验收标准、子工作项）
     * 在"没有可检查的东西"时条件天然成立，所以放过去；而"已到截止日期"在没填日期时**无法成立**，
     * 放过去等于给了一条"把截止日期清空就能绕过"的路。拦住它不会造成死路——原因里会写清
     * "这条还没设截止日期"，设一个日期就通了。</p>
     */
    private String checkPrerequisites(List<String> prerequisites, Issue issue) {
        if (prerequisites == null || prerequisites.isEmpty() || issue == null) return null;
        for (String raw : prerequisites) {
            String prerequisite = trimToNull(raw);
            if (prerequisite == null) continue;
            switch (prerequisite.toUpperCase(Locale.ROOT)) {
                case PREREQUISITE_ACCEPTANCE_DONE: {
                    List<IssueDTO.AcceptanceCriterion> criteria =
                            IssueDTO.parseAcceptanceCriteria(issue.getAcceptanceCriteria());
                    if (criteria.isEmpty()) continue;   // 没写验收标准 → 不拦
                    long open = criteria.stream().filter(c -> !c.isDone()).count();
                    if (open > 0) {
                        return "验收标准还有 " + open + " 项没勾完（共 " + criteria.size() + " 项）";
                    }
                    break;
                }
                case PREREQUISITE_HAS_COMMENT: {
                    Long count = commentMapper.selectCount(
                            new LambdaQueryWrapper<Comment>().eq(Comment::getIssueId, issue.getId()));
                    if (count == null || count == 0) {
                        return "这一步要求工作项下至少有一条评论（现在一条都没有）";
                    }
                    break;
                }
                case PREREQUISITE_CHILDREN_DONE: {
                    List<Issue> children = issueMapper.selectList(
                            new LambdaQueryWrapper<Issue>().eq(Issue::getParentId, issue.getId()));
                    // 一个子工作项都没有 → 不拦：和 ACCEPTANCE_DONE 同一条口径，
                    // 否则"没拆过子任务"的卡片会因为配了这个条件而永远推不动
                    if (children.isEmpty()) break;
                    long open = children.stream()
                            .filter(c -> !"DONE".equalsIgnoreCase(c.getStatus()))
                            .count();
                    if (open > 0) {
                        return "子工作项还有 " + open + " 个没完成（共 " + children.size() + " 个）";
                    }
                    break;
                }
                case PREREQUISITE_DUE_DATE_REACHED: {
                    LocalDate due = issue.getDueDate();
                    if (due == null) {
                        // 见方法注释：这一条在"没填日期"时拦，而且把"该做什么"写进原因里
                        return "这一步要求已到截止日期，但这条工作项还没设截止日期（先设一个日期）";
                    }
                    LocalDate today = LocalDate.now();
                    if (due.isAfter(today)) {
                        return "还没到截止日期（" + due + "），这一步要等到了才能走";
                    }
                    break;
                }
                case PREREQUISITE_HAS_ATTACHMENT: {
                    Long count = attachmentMapper.selectCount(
                            new LambdaQueryWrapper<Attachment>().eq(Attachment::getIssueId, issue.getId()));
                    if (count == null || count == 0) {
                        return "这一步要求工作项至少有一个附件（现在一个都没有）";
                    }
                    break;
                }
                default:
                    log.warn("忽略未知前提条件: {}", raw);
            }
        }
        return null;
    }

    // ========== 预设模板 ==========

    private WorkflowConfig buildTemplateConfig(String templateName, List<BoardColumn> columns) {
        if (columns.isEmpty()) return null;

        switch (templateName) {
            case "scrum":
                return buildScrumTemplate(columns);
            case "kanban":
                return buildKanbanTemplate(columns);
            case "bug":
                return buildBugTemplate(columns);
            default:
                return null;
        }
    }

    /** Scrum: Backlog → In Progress → Review → Done */
    private WorkflowConfig buildScrumTemplate(List<BoardColumn> columns) {
        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(columns.stream().map(c -> {
            WorkflowNode n = new WorkflowNode();
            n.setColumnId(c.getId());
            n.setName(c.getName());
            n.setColor(c.getColor());
            n.setIsTerminal(c.getName().contains("完成") || c.getName().equalsIgnoreCase("done"));
            return n;
        }).collect(Collectors.toList()));

        List<WorkflowTransition> transitions = new ArrayList<>();
        for (int i = 0; i < columns.size() - 1; i++) {
            WorkflowTransition t = new WorkflowTransition();
            t.setFromColumnId(columns.get(i).getId());
            t.setToColumnId(columns.get(i + 1).getId());
            t.setConditions(Collections.emptyList());
            transitions.add(t);
        }
        // 允许回退
        for (int i = columns.size() - 1; i > 0; i--) {
            WorkflowTransition t = new WorkflowTransition();
            t.setFromColumnId(columns.get(i).getId());
            t.setToColumnId(columns.get(i - 1).getId());
            t.setConditions(Collections.emptyList());
            transitions.add(t);
        }
        config.setTransitions(transitions);
        return config;
    }

    /** Kanban: Todo → Doing → Done (只允许前进) */
    private WorkflowConfig buildKanbanTemplate(List<BoardColumn> columns) {
        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(columns.stream().map(c -> {
            WorkflowNode n = new WorkflowNode();
            n.setColumnId(c.getId());
            n.setName(c.getName());
            n.setColor(c.getColor());
            n.setIsTerminal(c.getName().contains("完成") || c.getName().equalsIgnoreCase("done"));
            return n;
        }).collect(Collectors.toList()));

        List<WorkflowTransition> transitions = new ArrayList<>();
        for (int i = 0; i < columns.size() - 1; i++) {
            WorkflowTransition t = new WorkflowTransition();
            t.setFromColumnId(columns.get(i).getId());
            t.setToColumnId(columns.get(i + 1).getId());
            t.setConditions(Collections.emptyList());
            transitions.add(t);
        }
        config.setTransitions(transitions);
        return config;
    }

    /** Bug: 只允许前进，禁止回退 */
    private WorkflowConfig buildBugTemplate(List<BoardColumn> columns) {
        return buildKanbanTemplate(columns); // Bug 跟踪与 Kanban 相同的单向流
    }

    // ========== 辅助方法 ==========

    private void validateConfig(Long projectId, WorkflowConfig config) {
        if (config.getNodes() == null || config.getNodes().isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工作流至少需要一个节点");
        }
        // 节点是流程状态，名字必须人看得懂（它同时会成为看板列名）
        for (WorkflowNode node : config.getNodes()) {
            if (trimToNull(node.getName()) == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "工作流节点「" + node.getNodeKey() + "」还没有名字");
            }
        }
        // 校验所有 columnId 属于该项目
        List<Long> columnIds = config.getNodes().stream()
                .map(WorkflowNode::getColumnId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (!columnIds.isEmpty()) {
            long validCount = boardColumnMapper.selectCount(
                    new LambdaQueryWrapper<BoardColumn>()
                            .eq(BoardColumn::getProjectId, projectId)
                            .in(BoardColumn::getId, columnIds));
            if (validCount != columnIds.size()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "工作流节点包含不属于该项目的列");
            }
        }
        // 一个看板列只能是一个节点的落脚点：两个节点共列，工作项就说不清在流程的哪一步
        Set<Long> seenColumns = new LinkedHashSet<>();
        for (WorkflowNode node : config.getNodes()) {
            if (node.getColumnId() == null) continue;
            if (!seenColumns.add(node.getColumnId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "看板列只能对应一个流程节点（「" + node.getName() + "」重复绑定了同一列）");
            }
        }
        // 节点责任人必须是个真实存在的用户：否则配错了没人能推进，还查不出为什么
        for (WorkflowNode node : config.getNodes()) {
            if (node.getOwnerUserId() != null && userMapper.selectById(node.getOwnerUserId()) == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "节点「" + node.getName() + "」的责任人不存在（userId=" + node.getOwnerUserId() + "）");
            }
        }
        // 至少一个终态节点
        boolean hasTerminal = config.getNodes().stream()
                .anyMatch(n -> Boolean.TRUE.equals(n.getIsTerminal()));
        if (!hasTerminal) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工作流至少需要一个终态节点");
        }
        // 前提条件与「谁可以做」只认白名单（v2.22.18，BUG-186）。
        // 以前不校验：配了不认识的字符串，后端 log.warn 一声、判定时静默跳过，而界面照样显示
        // "这一步有前提/有条件"——用户以为配上了，其实什么都没拦（前提）或谁都走不了（条件）。
        if (config.getTransitions() != null) {
            for (WorkflowTransition transition : config.getTransitions()) {
                if (transition == null) continue;
                String edge = edgeLabel(config, transition);
                if (transition.getPrerequisites() != null) {
                    for (String raw : transition.getPrerequisites()) {
                        String key = trimToNull(raw);
                        if (key == null) continue;
                        if (!KNOWN_PREREQUISITES.contains(key.toUpperCase(Locale.ROOT))) {
                            throw new BusinessException(ResultCode.BAD_REQUEST,
                                    edge + "的前提条件「" + key + "」不认识（可选："
                                            + String.join(" / ", KNOWN_PREREQUISITES) + "）");
                        }
                    }
                }
                if (transition.getConditions() != null) {
                    for (String raw : transition.getConditions()) {
                        String key = trimToNull(raw);
                        if (key == null) continue;
                        if (!KNOWN_CONDITIONS.contains(key.toUpperCase(Locale.ROOT))) {
                            throw new BusinessException(ResultCode.BAD_REQUEST,
                                    edge + "的条件「" + key + "」不认识（可选："
                                            + String.join(" / ", KNOWN_CONDITIONS) + "）");
                        }
                    }
                }
            }
        }
    }

    /** 连线的人话名字（报错时让用户知道是哪一条），取不到就退回 id */
    private String edgeLabel(WorkflowConfig config, WorkflowTransition transition) {
        String from = nodeNameByKey(config, transition.getFromNodeKey(), transition.getFromColumnId());
        String to = nodeNameByKey(config, transition.getToNodeKey(), transition.getToColumnId());
        if (from == null && to == null) return "这条连线";
        return "「" + (from == null ? "?" : from) + "」→「" + (to == null ? "?" : to) + "」";
    }

    private String nodeNameByKey(WorkflowConfig config, String nodeKey, Long columnId) {
        if (config == null || config.getNodes() == null) return null;
        for (WorkflowNode node : config.getNodes()) {
            boolean keyHit = nodeKey != null && nodeKey.equals(node.getNodeKey());
            boolean colHit = nodeKey == null && columnId != null && columnId.equals(node.getColumnId());
            if (keyHit || colHit) return node.getName();
        }
        return null;
    }

    /** 按列 id 找节点（节点 = 看板列） */
    private WorkflowNode findNode(WorkflowVO wf, Long columnId) {
        if (wf == null || wf.getConfig() == null || wf.getConfig().getNodes() == null || columnId == null) {
            return null;
        }
        return wf.getConfig().getNodes().stream()
                .filter(n -> Objects.equals(n.getColumnId(), columnId))
                .findFirst().orElse(null);
    }

    /** 用户显示名：优先昵称（User 表没有昵称字段，这里退到用户名），最后兜底成"用户#id" */
    private String displayName(Long userId) {
        if (userId == null) return "未指定";
        User user = userMapper.selectById(userId);
        if (user == null) return "用户#" + userId;
        return user.getUsername() != null ? user.getUsername() : "用户#" + userId;
    }

    private WorkflowVO toVO(Workflow wf) {
        WorkflowVO vo = new WorkflowVO();
        vo.setId(wf.getId());
        vo.setProjectId(wf.getProjectId());
        vo.setIssueType(wf.getIssueType());
        vo.setName(wf.getName());
        vo.setIsActive(wf.getIsActive() == 1);
        vo.setIsDefault(wf.getIsDefault() == 1);
        try {
            vo.setConfig(objectMapper.readValue(wf.getConfig(), WorkflowConfig.class));
        } catch (Exception e) {
            log.error("解析工作流配置失败, workflowId={}", wf.getId(), e);
            vo.setConfig(new WorkflowConfig());
        }
        WorkflowConfig config = vo.getConfig();
        if (config == null) return vo;

        // 老配置（只有 columnId）在读出时就补上身份与坐标：画布不该看到"没有 key 的节点"，
        // 否则拖连线时两边对不上，用户会以为是设计器坏了
        fillNodeIdentity(config);

        // 责任人名字回填：设计器/看板都要显示"这一步谁负责"，别让前端再查一遍用户
        if (config.getNodes() != null) {
            config.getNodes().forEach(n -> {
                if (n.getOwnerUserId() != null) {
                    n.setOwnerName(displayName(n.getOwnerUserId()));
                }
            });
        }
        // 终态以**看板列上的标记**为准回填（v2.22.13）：终态只能有一个来源，
        // 否则"设计器说终态、看板说不是"就成了两套事实。列上没标记（null）才保留配置里的值。
        overlayTerminalFlags(config);
        // 名字/颜色同理（v2.22.26）：列是这两个字段的**唯一存放处**，节点只是引用。
        // 不覆盖的话，列改名之后设计器里还挂着旧名字——同一列在两页上叫两个名字。
        overlayColumnIdentity(config);
        return vo;
    }

    /**
     * 读侧对齐：绑定到看板列的节点，名字与颜色一律取列上的值（v2.22.26，BUG-199）。
     *
     * <p>以前节点自己存一份 name/color，列也存一份，两边各改各的：实测把列「待办」改名成
     * 「待办改」，看板显示新名字、设计器还显示「待办」；反过来在设计器里改节点名，
     * 看板也纹丝不动。谁都不是权威，用户只能猜哪个是真的。</p>
     *
     * <p>现在规则只有一条：**列说了算**。节点没有 columnId（自由节点）时才用自己的名字。</p>
     */
    private void overlayColumnIdentity(WorkflowConfig config) {
        if (config == null || config.getNodes() == null) return;
        List<Long> columnIds = config.getNodes().stream()
                .map(WorkflowNode::getColumnId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (columnIds.isEmpty()) return;
        Map<Long, BoardColumn> byId = new HashMap<>();
        for (BoardColumn column : boardColumnMapper.selectBatchIds(columnIds)) {
            byId.put(column.getId(), column);
        }
        for (WorkflowNode node : config.getNodes()) {
            BoardColumn column = node.getColumnId() != null ? byId.get(node.getColumnId()) : null;
            if (column == null) continue;
            if (trimToNull(column.getName()) != null) node.setName(column.getName());
            if (trimToNull(column.getColor()) != null) node.setColor(column.getColor());
        }
    }

    /** 读出自愈：节点的 isTerminal 与它对应的看板列对齐（一次批量查，不逐个查） */
    private void overlayTerminalFlags(WorkflowConfig config) {
        if (config == null || config.getNodes() == null) return;
        List<Long> columnIds = config.getNodes().stream()
                .map(WorkflowNode::getColumnId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (columnIds.isEmpty()) return;
        Map<Long, Integer> flags = new HashMap<>();
        for (BoardColumn column : boardColumnMapper.selectBatchIds(columnIds)) {
            if (column.getIsTerminal() != null) flags.put(column.getId(), column.getIsTerminal());
        }
        if (flags.isEmpty()) return;
        for (WorkflowNode node : config.getNodes()) {
            Integer flag = node.getColumnId() != null ? flags.get(node.getColumnId()) : null;
            if (flag != null) node.setIsTerminal(flag == 1);
        }
    }

    /** 只读侧归一化：补 nodeKey/坐标、对齐连线两端（不建列、不校验） */
    private void fillNodeIdentity(WorkflowConfig config) {
        if (config.getNodes() == null) return;
        int index = 0;
        Map<Long, WorkflowNode> byColumn = new LinkedHashMap<>();
        Set<String> usedKeys = new LinkedHashSet<>();
        for (WorkflowNode node : config.getNodes()) {
            String key = trimToNull(node.getNodeKey());
            if (key == null) {
                key = node.getColumnId() != null ? "col-" + node.getColumnId() : "n-old-" + index;
            }
            if (!usedKeys.add(key)) {
                key = key + "-" + index;   // 手工改过的坏数据也别让整页打不开
            }
            node.setNodeKey(key);
            if (node.getX() == null) node.setX(40 + index * 200);
            if (node.getY() == null) node.setY(80);
            index++;
            if (node.getColumnId() != null) byColumn.put(node.getColumnId(), node);
        }
        Map<String, WorkflowNode> byKey = new LinkedHashMap<>();
        config.getNodes().forEach(n -> byKey.put(n.getNodeKey(), n));
        if (config.getTransitions() == null) return;
        for (WorkflowTransition t : config.getTransitions()) {
            WorkflowNode from = resolveNode(t.getFromNodeKey(), t.getFromColumnId(), byKey, byColumn);
            WorkflowNode to = resolveNode(t.getToNodeKey(), t.getToColumnId(), byKey, byColumn);
            if (from != null) {
                t.setFromNodeKey(from.getNodeKey());
                t.setFromColumnId(from.getColumnId());
            }
            if (to != null) {
                t.setToNodeKey(to.getNodeKey());
                t.setToColumnId(to.getColumnId());
            }
        }
    }

    private String getColumnName(Long projectId, Long columnId) {
        if (columnId == null) return "未知";
        BoardColumn col = boardColumnMapper.selectById(columnId);
        return col != null ? col.getName() : "未知";
    }

    private boolean matchesAnyCondition(List<String> conditions, Issue issue, Long operatorId) {
        if (operatorId == null) return conditions.isEmpty();
        for (String raw : conditions) {
            if (raw == null) continue;
            String condition = raw.trim().toUpperCase(Locale.ROOT);
            switch (condition) {
                case "ASSIGNEE":
                    if (Objects.equals(issue.getAssigneeId(), operatorId)) return true;
                    break;
                case "REPORTER":
                    if (Objects.equals(issue.getReporterId(), operatorId)) return true;
                    break;
                case "ROLE_ADMIN":
                    if (isProjectAdmin(issue.getProjectId(), operatorId)) return true;
                    break;
                default:
                    log.warn("忽略未知工作流条件: {}", raw);
            }
        }
        return false;
    }

    private boolean isProjectAdmin(Long projectId, Long userId) {
        if (accessControlService.isSystemAdmin(userId)) return true;
        Project project = projectMapper.selectById(projectId);
        if (project == null) return false;
        if (Objects.equals(project.getOwnerId(), userId)) return true;
        return accessControlService.isTeamAdmin(userId, project.getTeamId());
    }
}
