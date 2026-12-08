package com.mimo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mimo.common.BusinessException;
import com.mimo.dto.WorkflowDTO.AvailableTransitionVO;
import com.mimo.dto.WorkflowDTO.SaveWorkflowRequest;
import com.mimo.dto.WorkflowDTO.WorkflowConfig;
import com.mimo.dto.WorkflowDTO.WorkflowNode;
import com.mimo.dto.WorkflowDTO.WorkflowTransition;
import com.mimo.dto.WorkflowDTO.WorkflowVO;
import com.mimo.entity.BoardColumn;
import com.mimo.entity.Issue;
import com.mimo.entity.Project;
import com.mimo.entity.User;
import com.mimo.entity.Workflow;
import com.mimo.entity.Comment;
import com.mimo.mapper.AttachmentMapper;
import com.mimo.mapper.BoardColumnMapper;
import com.mimo.mapper.CommentMapper;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.TeamMemberMapper;
import com.mimo.mapper.UserMapper;
import com.mimo.mapper.WorkflowMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkflowServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Mock
    private WorkflowMapper workflowMapper;
    @Mock
    private BoardColumnMapper boardColumnMapper;
    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private TeamMemberMapper teamMemberMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private IssueMapper issueMapper;
    @Mock
    private CommentMapper commentMapper;
    @Mock
    private AttachmentMapper attachmentMapper;
    @Mock
    private RoleService roleService;

    @Test
    void shouldAllowAnyTransitionWhenProjectHasNoWorkflow() {
        when(workflowMapper.selectOne(any())).thenReturn(null);

        boolean allowed = service().validateTransition(issue(1L, 2L), 10L, 20L, 99L);

        assertThat(allowed).isTrue();
        verify(boardColumnMapper, never()).selectById(anyLong());
    }

    @Test
    void shouldAllowMoveInsideSameColumn() {
        when(workflowMapper.selectOne(any())).thenReturn(workflow());

        boolean allowed = service().validateTransition(issue(1L, 2L), 10L, 10L, 99L);

        assertThat(allowed).isTrue();
    }

    /**
     * 目标列**不在工作流里**时的报错（v2.22.26 改了措辞）。
     *
     * <p>以前统一说「工作流不允许从 A 转换到 B」，用户会去查权限和条件；实际原因是这一列
     * 根本没接进流程（新建的列最容易撞上）。现在直接说清楚，并告诉去哪儿修。</p>
     */
    @Test
    void shouldRejectTransitionToColumnOutsideWorkflow() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConfig(twoNodeConfig()));
        when(boardColumnMapper.selectById(10L)).thenReturn(column("待办"));
        when(boardColumnMapper.selectById(30L)).thenReturn(column("已上线"));

        assertThatThrownBy(() -> service().validateTransition(issue(10L, 30L), 10L, 30L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还没接入工作流")
                .hasMessageContaining("已上线");
    }

    /** 两端都在工作流里、只是没这条连线 → 仍然说"不允许"，别说成"没接入" */
    @Test
    void shouldRejectTransitionNotDefinedInWorkflow() {
        WorkflowNode a = new WorkflowNode();
        a.setColumnId(10L);
        a.setName("待办");
        WorkflowNode b = new WorkflowNode();
        b.setColumnId(20L);
        b.setName("进行中");
        WorkflowNode c = new WorkflowNode();
        c.setColumnId(30L);
        c.setName("已上线");
        WorkflowTransition t = new WorkflowTransition();
        t.setFromColumnId(10L);
        t.setToColumnId(20L);
        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(List.of(a, b, c));
        config.setTransitions(List.of(t));
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConfig(config));
        when(boardColumnMapper.selectById(10L)).thenReturn(column("待办"));
        when(boardColumnMapper.selectById(30L)).thenReturn(column("已上线"));

        assertThatThrownBy(() -> service().validateTransition(issue(10L, 30L), 10L, 30L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不允许")
                .hasMessageContaining("待办")
                .hasMessageContaining("已上线");
    }

    @Test
    void shouldAllowAssigneeToPassAssigneeCondition() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConditions(List.of("ASSIGNEE")));
        Issue issue = issue(10L, 20L);
        issue.setAssigneeId(99L);

        boolean allowed = service().validateTransition(issue, 10L, 20L, 99L);

        assertThat(allowed).isTrue();
    }

    @Test
    void shouldRejectNonAssigneeWhenOnlyAssigneeConditionMatches() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConditions(List.of("ASSIGNEE")));
        Issue issue = issue(10L, 20L);
        issue.setAssigneeId(99L);
        issue.setReporterId(100L);

        assertThatThrownBy(() -> service().validateTransition(issue, 10L, 20L, 100L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("条件");
    }

    @Test
    void shouldAllowReporterToPassReporterCondition() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConditions(List.of("REPORTER")));
        Issue issue = issue(10L, 20L);
        issue.setReporterId(100L);

        assertThat(service().validateTransition(issue, 10L, 20L, 100L)).isTrue();
    }

    @Test
    void shouldTreatProjectOwnerAsAdminForRoleAdminCondition() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConditions(List.of("ROLE_ADMIN")));
        when(userMapper.selectById(99L)).thenReturn(user(99L, "ROLE_MEMBER"));
        when(projectMapper.selectById(7L)).thenReturn(project(7L, 99L));

        assertThat(service().validateTransition(issue(10L, 20L), 10L, 20L, 99L)).isTrue();
    }

    @Test
    void shouldRejectNonAdminWhenRoleAdminConditionRequired() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConditions(List.of("ROLE_ADMIN")));
        when(userMapper.selectById(100L)).thenReturn(user(100L, "ROLE_MEMBER"));
        when(projectMapper.selectById(7L)).thenReturn(project(7L, 99L));
        when(teamMemberMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().validateTransition(issue(10L, 20L), 10L, 20L, 100L))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void shouldExposeConfiguredTransitionsForCurrentColumn() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConditions(List.of("ASSIGNEE")));
        when(boardColumnMapper.selectById(20L)).thenReturn(column("进行中"));

        List<AvailableTransitionVO> transitions = service().getAvailableTransitions(7L, "STORY", 10L);

        assertThat(transitions).hasSize(1);
        assertThat(transitions.get(0).getToColumnId()).isEqualTo(20L);
        assertThat(transitions.get(0).getToColumnName()).isEqualTo("进行中");
        assertThat(transitions.get(0).getConditions()).containsExactly("ASSIGNEE");
    }

    @Test
    void shouldCreateWorkflowWhenProjectHasNone() {
        when(workflowMapper.selectOne(any())).thenReturn(null);
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);

        WorkflowVO vo = service().saveWorkflow(request(), 9L);

        assertThat(vo.getProjectId()).isEqualTo(7L);
        assertThat(vo.getIssueType()).isEqualTo("STORY");
        assertThat(vo.getConfig().getNodes()).hasSize(2);
        verify(workflowMapper).insert(any(Workflow.class));
        verify(workflowMapper, never()).updateById(any());
    }

    @Test
    void shouldUpdateExistingWorkflowInsteadOfInserting() {
        Workflow existing = workflow();
        existing.setName("旧名称");
        when(workflowMapper.selectOne(any())).thenReturn(existing);
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);

        WorkflowVO vo = service().saveWorkflow(request(), 9L);

        assertThat(vo.getName()).isEqualTo("新工作流");
        verify(workflowMapper).updateById(existing);
        verify(workflowMapper, never()).insert(any());
    }

    @Test
    void shouldRejectNodesThatBelongToAnotherProject() {
        when(boardColumnMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service().saveWorkflow(request(), 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不属于该项目");

        verify(workflowMapper, never()).insert(any());
    }

    @Test
    void shouldRejectWorkflowWithoutTerminalNode() {
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);
        SaveWorkflowRequest request = request();
        request.getConfig().getNodes().forEach(node -> node.setIsTerminal(false));

        assertThatThrownBy(() -> service().saveWorkflow(request, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("终态");
    }

    @Test
    void shouldBuildScrumTemplateWithForwardAndBackwardTransitions() {
        when(workflowMapper.selectOne(any())).thenReturn(null);
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(
                column(10L, "待办", 0), column(20L, "进行中", 1), column(30L, "已完成", 2)));
        when(boardColumnMapper.selectCount(any())).thenReturn(3L);

        WorkflowVO vo = service().applyTemplate(7L, "STORY", "scrum", 9L);

        assertThat(vo.getConfig().getTransitions()).hasSize(4);
        assertThat(vo.getConfig().getNodes()).hasSize(3);
        assertThat(vo.getConfig().getNodes().get(2).getIsTerminal()).isTrue();
    }

    @Test
    void shouldRejectUnknownWorkflowTemplate() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(column(10L, "待办", 0)));

        assertThatThrownBy(() -> service().applyTemplate(7L, "STORY", "waterfall", 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("未知模板");
    }

    @Test
    void shouldListAllProjectColumnsWhenNoWorkflowConfigured() {
        when(workflowMapper.selectOne(any())).thenReturn(null);
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(
                column(10L, "待办", 0), column(20L, "进行中", 1), column(30L, "已完成", 2)));

        List<AvailableTransitionVO> transitions = service().getAvailableTransitions(7L, "STORY", 10L);

        assertThat(transitions).extracting(AvailableTransitionVO::getToColumnId)
                .containsExactly(20L, 30L);
        assertThat(transitions.get(0).getConditions()).isEmpty();
    }

    @Test
    void shouldRejectNonOwnerWhenNodeHasOwner() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithOwner(300L));
        when(userMapper.selectById(300L)).thenReturn(user(300L, "ROLE_MEMBER"));
        when(userMapper.selectById(99L)).thenReturn(user(99L, "ROLE_MEMBER"));
        when(projectMapper.selectById(7L)).thenReturn(project(7L, 500L));
        when(teamMemberMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service().validateTransition(issue(10L, 20L), 10L, 20L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("这一步由「user-300」负责");
    }

    @Test
    void shouldAllowNodeOwnerToPushForward() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithOwner(300L));
        when(userMapper.selectById(300L)).thenReturn(user(300L, "ROLE_MEMBER"));

        assertThat(service().validateTransition(issue(10L, 20L), 10L, 20L, 300L)).isTrue();
    }

    @Test
    void shouldLetProjectAdminOverrideNodeOwner() {
        // 责任人休假/离职时流程不能卡死：项目管理员永远能推进
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithOwner(300L));
        when(projectMapper.selectById(7L)).thenReturn(project(7L, 99L));

        assertThat(service().validateTransition(issue(10L, 20L), 10L, 20L, 99L)).isTrue();
    }

    @Test
    void shouldTellFrontendWhoBlocksTheNextStep() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithOwner(300L));
        when(userMapper.selectById(300L)).thenReturn(user(300L, "ROLE_MEMBER"));
        when(userMapper.selectById(99L)).thenReturn(user(99L, "ROLE_MEMBER"));
        when(projectMapper.selectById(7L)).thenReturn(project(7L, 500L));
        when(boardColumnMapper.selectById(20L)).thenReturn(column("进行中"));

        List<AvailableTransitionVO> mine = service().getAvailableTransitions(7L, "STORY", 10L, 99L);
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).getAllowed()).isFalse();
        assertThat(mine.get(0).getReason()).contains("这一步由「user-300」负责");
        assertThat(mine.get(0).getFromOwnerId()).isEqualTo(300L);
        assertThat(mine.get(0).getFromOwnerName()).isEqualTo("user-300");

        List<AvailableTransitionVO> owners = service().getAvailableTransitions(7L, "STORY", 10L, 300L);
        assertThat(owners.get(0).getAllowed()).isTrue();
        assertThat(owners.get(0).getReason()).isNull();
    }

    @Test
    void shouldRejectWorkflowWhoseNodeOwnerDoesNotExist() {
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);
        when(userMapper.selectById(300L)).thenReturn(null);
        SaveWorkflowRequest request = request();
        request.getConfig().getNodes().get(0).setOwnerUserId(300L);

        assertThatThrownBy(() -> service().saveWorkflow(request, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("责任人不存在");
    }

    @Test
    void shouldExposeNodeOwnerNameOnWorkflowRead() {
        when(workflowMapper.exists(any())).thenReturn(false);
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(column(10L, "待办", 0)));
        when(userMapper.selectById(300L)).thenReturn(user(300L, "ROLE_MEMBER"));
        Workflow wf = workflowWithOwner(300L);
        when(workflowMapper.selectList(any())).thenReturn(List.of(wf));

        List<WorkflowVO> list = service().listByProject(7L, 9L);

        assertThat(list).hasSize(1);
        assertThat(list.get(0).getConfig().getNodes().get(0).getOwnerName()).isEqualTo("user-300");
    }

    private Workflow workflowWithOwner(Long ownerId) {
        WorkflowNode from = new WorkflowNode();
        from.setColumnId(10L);
        from.setName("待办");
        from.setIsTerminal(false);
        from.setOwnerUserId(ownerId);
        WorkflowNode to = new WorkflowNode();
        to.setColumnId(20L);
        to.setName("进行中");
        to.setIsTerminal(true);

        WorkflowTransition transition = new WorkflowTransition();
        transition.setFromColumnId(10L);
        transition.setToColumnId(20L);
        transition.setConditions(List.of());

        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(List.of(from, to));
        config.setTransitions(List.of(transition));

        try {
            Workflow wf = new Workflow();
            wf.setId(1L);
            wf.setProjectId(7L);
            wf.setIssueType("STORY");
            wf.setIsActive(1);
            wf.setIsDefault(0);
            wf.setConfig(JSON.writeValueAsString(config));
            return wf;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void shouldAutoGenerateDefaultWorkflowsForAllIssueTypes() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(
                column(10L, "待办", 0), column(20L, "进行中", 1), column(30L, "已完成", 2)));
        when(workflowMapper.exists(any())).thenReturn(false);

        service().ensureDefaultWorkflows(7L, 9L);

        ArgumentCaptor<Workflow> captor = ArgumentCaptor.forClass(Workflow.class);
        verify(workflowMapper, times(3)).insert(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(Workflow::getIssueType)
                .containsExactly("STORY", "TASK", "BUG");
        Workflow first = captor.getAllValues().get(0);
        assertThat(first.getIsDefault()).isEqualTo(1);
        assertThat(first.getIsActive()).isEqualTo(1);
        assertThat(first.getName()).contains("自动生成");
        assertThat(first.getConfig()).contains("transitions");
    }

    @Test
    void shouldNotRegenerateWorkflowThatAlreadyExists() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(column(10L, "待办", 0)));
        when(workflowMapper.exists(any())).thenReturn(true);

        service().ensureDefaultWorkflows(7L, 9L);

        verify(workflowMapper, never()).insert(any());
    }

    @Test
    void shouldSkipAutoGenerationWhenProjectHasNoColumns() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of());

        service().ensureDefaultWorkflows(7L, 9L);

        verify(workflowMapper, never()).insert(any());
        verify(workflowMapper, never()).exists(any());
    }

    // ===== v2.22.0：自由节点（节点是流程状态，列由它投影） =====

    @Test
    void shouldCreateBoardColumnForFreeNode() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(column(10L, "待办", 1)));
        when(boardColumnMapper.selectCount(any())).thenReturn(3L);
        when(workflowMapper.selectOne(any())).thenReturn(null);
        when(boardColumnMapper.insert(any())).thenAnswer(inv -> {
            BoardColumn inserted = inv.getArgument(0);
            inserted.setId(99L);
            return 1;
        });

        SaveWorkflowRequest request = request();
        WorkflowNode deploy = new WorkflowNode();
        deploy.setName("上线");
        deploy.setColor("#67C23A");
        deploy.setIsTerminal(true);
        List<WorkflowNode> nodes = new ArrayList<>(request.getConfig().getNodes());
        nodes.add(deploy);
        request.getConfig().setNodes(nodes);

        WorkflowVO vo = service().saveWorkflow(request, 9L);

        // 建列不是悄悄做的：接口要把"我给你补了哪一列"带回去
        assertThat(vo.getCreatedColumns()).containsExactly("上线");
        WorkflowNode saved = vo.getConfig().getNodes().stream()
                .filter(n -> "上线".equals(n.getName())).findFirst().orElseThrow();
        assertThat(saved.getColumnId()).isEqualTo(99L);
        assertThat(saved.getNodeKey()).isNotBlank();
        assertThat(saved.getX()).isNotNull();
    }

    @Test
    void shouldAssignNodeKeysAndAlignTransitionEnds() {
        when(boardColumnMapper.selectList(any())).thenReturn(List.of());
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);
        when(workflowMapper.selectOne(any())).thenReturn(null);

        WorkflowVO vo = service().saveWorkflow(request(), 9L);

        assertThat(vo.getConfig().getNodes()).allSatisfy(n -> assertThat(n.getNodeKey()).isNotBlank());
        // 旧写法（只给 columnId）保存后两端都要能对上：画布按 key 连线，看板按 columnId 判定
        assertThat(vo.getConfig().getTransitions().get(0).getFromNodeKey()).isEqualTo("col-10");
        assertThat(vo.getConfig().getTransitions().get(0).getToNodeKey()).isEqualTo("col-20");
        assertThat(vo.getConfig().getTransitions().get(0).getFromColumnId()).isEqualTo(10L);
        assertThat(vo.getConfig().getTransitions().get(0).getToColumnId()).isEqualTo(20L);
    }

    @Test
    void shouldRejectTransitionPointingToMissingNode() {
        SaveWorkflowRequest request = request();
        WorkflowTransition broken = new WorkflowTransition();
        broken.setFromNodeKey("nope");
        broken.setToNodeKey("col-20");
        request.getConfig().setTransitions(List.of(broken));

        assertThatThrownBy(() -> service().saveWorkflow(request, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在的节点");
    }

    // ===== v2.22.0：前提条件「验收标准全部勾完」 =====

    @Test
    void shouldBlockWhenAcceptanceCriteriaUnfinished() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisite());
        Issue issue = issue(10L, 20L);
        issue.setAcceptanceCriteria(criteria(false, false));

        assertThatThrownBy(() -> service().validateTransition(issue, 10L, 20L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("验收标准还有 2 项没勾完");
    }

    @Test
    void shouldAllowWhenAcceptanceCriteriaAllDone() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisite());
        Issue issue = issue(10L, 20L);
        issue.setAcceptanceCriteria(criteria(true, true));

        assertThat(service().validateTransition(issue, 10L, 20L, 99L)).isTrue();
    }

    @Test
    void shouldNotBlockWhenIssueHasNoAcceptanceCriteria() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisite());
        Issue issue = issue(10L, 20L);
        issue.setAcceptanceCriteria(null);

        // 一条验收标准都没写的老任务不该被这条规则锁死
        assertThat(service().validateTransition(issue, 10L, 20L, 99L)).isTrue();
    }

    @Test
    void shouldExplainAcceptanceCriteriaInAvailableTransitions() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisite());
        Issue issue = issue(10L, 20L);
        issue.setAcceptanceCriteria(criteria(false, false));
        when(issueMapper.selectById(5L)).thenReturn(issue);

        List<AvailableTransitionVO> transitions =
                service().getAvailableTransitions(7L, "STORY", 10L, 99L, 5L);

        assertThat(transitions).hasSize(1);
        assertThat(transitions.get(0).getAllowed()).isFalse();
        assertThat(transitions.get(0).getReason()).contains("验收标准还有 2 项没勾完");
        assertThat(transitions.get(0).getPrerequisites()).containsExactly("ACCEPTANCE_DONE");
    }

    // ===== v2.22.13：前提条件又多了两条（评论 / 子工作项） =====

    @Test
    void shouldBlockWhenPrerequisiteAsksForCommentAndThereIsNone() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("HAS_COMMENT")));
        when(commentMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service().validateTransition(issue(10L, 20L), 10L, 20L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("至少有一条评论");
    }

    @Test
    void shouldAllowWhenPrerequisiteAsksForCommentAndOneExists() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("HAS_COMMENT")));
        when(commentMapper.selectCount(any())).thenReturn(1L);

        assertThat(service().validateTransition(issue(10L, 20L), 10L, 20L, 99L)).isTrue();
    }

    @Test
    void shouldBlockWhenChildIssuesAreNotAllDone() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("CHILDREN_DONE")));
        when(issueMapper.selectList(any())).thenReturn(List.of(playerIssue("DONE"), playerIssue("IN_PROGRESS")));

        assertThatThrownBy(() -> service().validateTransition(issue(10L, 20L), 10L, 20L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("子工作项还有 1 个没完成（共 2 个）");
    }

    @Test
    void shouldAllowWhenAllChildIssuesAreDone() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("CHILDREN_DONE")));
        when(issueMapper.selectList(any())).thenReturn(List.of(playerIssue("DONE")));

        assertThat(service().validateTransition(issue(10L, 20L), 10L, 20L, 99L)).isTrue();
    }

    @Test
    void shouldNotBlockChildrenPrerequisiteWhenIssueHasNoChildren() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("CHILDREN_DONE")));
        when(issueMapper.selectList(any())).thenReturn(List.of());

        // 没拆过子任务的老任务不该被这条规则锁死（和"没写验收标准"同一条口径）
        assertThat(service().validateTransition(issue(10L, 20L), 10L, 20L, 99L)).isTrue();
    }

    @Test
    void shouldSayWhyChildrenBlockedInAvailableTransitions() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("CHILDREN_DONE")));
        Issue current = issue(10L, 20L);
        when(issueMapper.selectById(5L)).thenReturn(current);
        when(issueMapper.selectList(any())).thenReturn(List.of(playerIssue("TODO")));

        List<AvailableTransitionVO> transitions =
                service().getAvailableTransitions(7L, "STORY", 10L, 99L, 5L);

        assertThat(transitions).hasSize(1);
        assertThat(transitions.get(0).getAllowed()).isFalse();
        assertThat(transitions.get(0).getReason()).contains("子工作项还有 1 个没完成");
        assertThat(transitions.get(0).getPrerequisites()).containsExactly("CHILDREN_DONE");
    }

    @Test
    void shouldKeepUnknownPrerequisiteFromBlockingAnyone() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("SOME_FUTURE_RULE")));

        // 判定时对不认识的规则仍然放行：**老数据**里可能还留着这种配置（v2.22.18 起保存时会拒，
        // 但已经存进库的不该在新版本里把人锁死）。这条只保证"不炸"，不代表"配了能生效"。
        assertThat(service().validateTransition(issue(10L, 20L), 10L, 20L, 99L)).isTrue();
    }

    // ===== v2.22.18：前提条件 3 → 5 条（已到截止日期 / 至少一个附件） =====

    @Test
    void shouldBlockDueDatePrerequisiteWhenIssueHasNoDueDate() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("DUE_DATE_REACHED")));

        // 这一条和验收标准/子工作项的口径**不同**：没填日期时无法"已到期"，放过去等于
        // "清空截止日期就能绕过"，所以拦住，并在原因里说清该做什么。
        assertThatThrownBy(() -> service().validateTransition(issue(10L, 20L), 10L, 20L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还没设截止日期");
    }

    @Test
    void shouldBlockDueDatePrerequisiteWhileDeadlineIsInTheFuture() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("DUE_DATE_REACHED")));
        Issue issue = issue(10L, 20L);
        issue.setDueDate(java.time.LocalDate.now().plusDays(3));

        assertThatThrownBy(() -> service().validateTransition(issue, 10L, 20L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还没到截止日期");
    }

    @Test
    void shouldAllowDueDatePrerequisiteOnceDeadlineArrived() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("DUE_DATE_REACHED")));
        Issue issue = issue(10L, 20L);

        issue.setDueDate(java.time.LocalDate.now());                    // 今天到期：到了
        assertThat(service().validateTransition(issue, 10L, 20L, 99L)).isTrue();

        issue.setDueDate(java.time.LocalDate.now().minusDays(1));       // 昨天到期：也到了
        assertThat(service().validateTransition(issue, 10L, 20L, 99L)).isTrue();
    }

    @Test
    void shouldBlockAttachmentPrerequisiteWhenThereIsNoAttachment() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("HAS_ATTACHMENT")));
        when(attachmentMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service().validateTransition(issue(10L, 20L), 10L, 20L, 99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("至少有一个附件");
    }

    @Test
    void shouldAllowAttachmentPrerequisiteWhenOneAttachmentExists() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("HAS_ATTACHMENT")));
        when(attachmentMapper.selectCount(any())).thenReturn(1L);

        assertThat(service().validateTransition(issue(10L, 20L), 10L, 20L, 99L)).isTrue();
    }

    @Test
    void shouldSayWhyDueDateBlockedInAvailableTransitions() {
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithPrerequisites(List.of("DUE_DATE_REACHED")));
        Issue current = issue(10L, 20L);
        current.setDueDate(java.time.LocalDate.now().plusDays(2));
        when(issueMapper.selectById(5L)).thenReturn(current);

        List<AvailableTransitionVO> transitions = service().getAvailableTransitions(7L, "STORY", 10L, 99L, 5L);

        // 界面上要能提前说清"为什么这一步点不动"，而不是点了再吃 403
        assertThat(transitions).hasSize(1);
        assertThat(transitions.get(0).getAllowed()).isFalse();
        assertThat(transitions.get(0).getReason()).contains("还没到截止日期");
    }

    // ===== v2.22.18：不认识的配置不许存进来（BUG-186） =====

    @Test
    void shouldRejectUnknownPrerequisiteOnSave() {
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);
        SaveWorkflowRequest request = request();
        request.getConfig().getTransitions().get(0).setPrerequisites(List.of("NOT_A_REAL_ONE"));

        // 以前：200 存下来、判定时静默跳过、界面照样挂锁图标 —— 配了不生效（BUG-186）
        assertThatThrownBy(() -> service().saveWorkflow(request, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不认识")
                .hasMessageContaining("NOT_A_REAL_ONE");
        verify(workflowMapper, never()).insert(any(Workflow.class));
        verify(workflowMapper, never()).updateById(any(Workflow.class));
    }

    @Test
    void shouldRejectUnknownConditionOnSave() {
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);
        SaveWorkflowRequest request = request();
        request.getConfig().getTransitions().get(0).setConditions(List.of("WHO_KNOWS"));

        // 未知条件的后果比前提更难看：matchesAnyCondition 返回 false → 这一步谁都走不了
        assertThatThrownBy(() -> service().saveWorkflow(request, 9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不认识")
                .hasMessageContaining("WHO_KNOWS");
    }

    @Test
    void shouldAcceptBothNewPrerequisitesOnSave() {
        when(workflowMapper.selectOne(any())).thenReturn(null);
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);
        SaveWorkflowRequest request = request();
        request.getConfig().getTransitions().get(0)
                .setPrerequisites(List.of("DUE_DATE_REACHED", "HAS_ATTACHMENT"));

        service().saveWorkflow(request, 9L);

        verify(workflowMapper).insert(any(Workflow.class));
    }

    // ===== v2.22.13：设计器里勾的「终态」要写回看板列 =====

    @Test
    void savingWorkflowShouldSyncTerminalFlagToColumn() {
        BoardColumn column = column(20L, "已上线", 2);
        column.setIsTerminal(0);                       // 改之前不是终态
        when(boardColumnMapper.selectCount(any())).thenReturn(1L);   // validateConfig：列都属于这个项目
        when(boardColumnMapper.selectById(20L)).thenReturn(column);
        when(boardColumnMapper.selectBatchIds(any())).thenReturn(List.of(column)); // toVO 回填用
        when(workflowMapper.selectOne(any())).thenReturn(null);

        service().saveWorkflow(saveRequestWithTerminal(20L, true, null), 99L);

        // 勾了终态 → 列上必须变成 1，否则"设计器说终态、看板说不是"就是两套事实
        ArgumentCaptor<BoardColumn> captor = ArgumentCaptor.forClass(BoardColumn.class);
        verify(boardColumnMapper).updateById(captor.capture());
        assertThat(captor.getValue().getIsTerminal()).isEqualTo(1);
    }

    @Test
    void savingWorkflowShouldNotTouchColumnTerminalWhenNodeDidNotSayAnything() {
        BoardColumn silent = column(20L, "已上线", 2);
        silent.setIsTerminal(0);
        BoardColumn done = column(21L, "已完成", 3);
        done.setIsTerminal(1);
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);
        // 注意：这里**没有**给 selectById(20L) 打桩——"没表态"的节点根本不该去查它那一列，
        // 真查了就是多一次没必要的查询（Mockito 的严格模式会当场报出来）
        when(boardColumnMapper.selectById(21L)).thenReturn(done);
        when(boardColumnMapper.selectBatchIds(any())).thenReturn(List.of(silent, done));
        when(workflowMapper.selectOne(any())).thenReturn(null);

        service().saveWorkflow(saveRequestWithTerminal(20L, null, 21L), 99L);

        // 节点没表态（null）≠ 不是终态：别去动它；已对齐的那一列也不该被白写一次
        verify(boardColumnMapper, never()).updateById(any());
    }

    private Workflow workflowWithPrerequisites(List<String> prerequisites) {
        WorkflowTransition transition = new WorkflowTransition();
        transition.setFromColumnId(10L);
        transition.setToColumnId(20L);
        transition.setConditions(List.of());
        transition.setPrerequisites(prerequisites);

        WorkflowConfig config = new WorkflowConfig();
        config.setTransitions(List.of(transition));
        try {
            Workflow wf = new Workflow();
            wf.setId(1L);
            wf.setProjectId(7L);
            wf.setIssueType("STORY");
            wf.setIsActive(1);
            wf.setIsDefault(0);
            wf.setConfig(JSON.writeValueAsString(config));
            return wf;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Issue playerIssue(String status) {
        Issue child = new Issue();
        child.setId(99L);
        child.setStatus(status);
        return child;
    }

    private SaveWorkflowRequest saveRequestWithTerminal(Long columnId, Boolean terminal) {
        return saveRequestWithTerminal(columnId, terminal, null);
    }

    /**
     * 造一份保存请求。
     *
     * @param terminal              第一个节点勾没勾终态（null = 没表态）
     * @param secondTerminalColumnId 非 null 时再加一个"已勾终态"的节点——
     *                               validateConfig 要求至少一个终态节点，而"没表态"这个用例正缺它
     */
    private SaveWorkflowRequest saveRequestWithTerminal(Long columnId, Boolean terminal, Long secondTerminalColumnId) {
        WorkflowNode node = new WorkflowNode();
        node.setNodeKey("col-" + columnId);
        node.setColumnId(columnId);
        node.setName("已上线");
        node.setIsTerminal(terminal);

        List<WorkflowNode> nodes = new ArrayList<>(List.of(node));
        if (secondTerminalColumnId != null) {
            WorkflowNode second = new WorkflowNode();
            second.setNodeKey("col-" + secondTerminalColumnId);
            second.setColumnId(secondTerminalColumnId);
            second.setName("已完成");
            second.setIsTerminal(true);
            nodes.add(second);
        }

        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(nodes);
        config.setTransitions(new ArrayList<>());

        SaveWorkflowRequest request = new SaveWorkflowRequest();
        request.setProjectId(7L);
        request.setIssueType("STORY");
        request.setName("带终态的工作流");
        request.setConfig(config);
        return request;
    }

    private Workflow workflowWithPrerequisite() {
        WorkflowTransition transition = new WorkflowTransition();
        transition.setFromColumnId(10L);
        transition.setToColumnId(20L);
        transition.setConditions(List.of());
        transition.setPrerequisites(List.of("ACCEPTANCE_DONE"));

        WorkflowConfig config = new WorkflowConfig();
        config.setTransitions(List.of(transition));
        try {
            Workflow wf = new Workflow();
            wf.setId(1L);
            wf.setProjectId(7L);
            wf.setIssueType("STORY");
            wf.setIsActive(1);
            wf.setIsDefault(0);
            wf.setConfig(JSON.writeValueAsString(config));
            return wf;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String criteria(boolean... done) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < done.length; i++) {
            if (i > 0) json.append(',');
            json.append("{\"id\":\"ac-").append(i).append("\",\"text\":\"第 ").append(i + 1)
                    .append(" 条\",\"done\":").append(done[i]).append('}');
        }
        return json.append(']').toString();
    }

    // ==================== v2.22.26：列与节点只能有一套事实（BUG-199/200/201） ====================

    /**
     * 列改名之后，设计器不能再显示旧名字。
     *
     * <p>实测（BUG-199）：把列「待办」改成「待办改」，看板显示新名字、工作流节点还是「待办」，
     * 同一列在两页上叫两个名字，谁都不是权威。</p>
     */
    @Test
    void shouldShowColumnNameOnNodeEvenIfConfigKeepsOldName() {
        WorkflowNode stale = new WorkflowNode();
        stale.setColumnId(10L);
        stale.setName("待办");
        stale.setColor("#909399");
        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(List.of(stale));
        config.setTransitions(List.of());

        BoardColumn renamed = column(10L, "待办改", 0);
        renamed.setColor("#67C23A");
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConfig(config));
        when(boardColumnMapper.selectBatchIds(any())).thenReturn(List.of(renamed));

        WorkflowVO vo = service().getActiveWorkflow(7L, "STORY");

        assertThat(vo.getConfig().getNodes().get(0).getName()).isEqualTo("待办改");
        assertThat(vo.getConfig().getNodes().get(0).getColor()).isEqualTo("#67C23A");
    }

    /** 反过来：在设计器里改节点名，要写回看板列（否则反方向又成了两套事实） */
    @Test
    void shouldWriteNodeRenameBackToBoardColumn() {
        when(workflowMapper.selectOne(any())).thenReturn(null);
        when(boardColumnMapper.selectCount(any())).thenReturn(2L);
        BoardColumn todo = column(10L, "待办", 0);
        todo.setIsTerminal(0);
        when(boardColumnMapper.selectById(10L)).thenReturn(todo);

        SaveWorkflowRequest request = request();
        request.getConfig().getNodes().get(0).setName("待处理");

        service().saveWorkflow(request, 9L);

        assertThat(todo.getName()).isEqualTo("待处理");
        verify(boardColumnMapper, atLeastOnce()).updateById(todo);
    }

    /**
     * 建列要接进在用工作流（BUG-200）：不接的话这列永远拖不进卡。
     * 连线规则：非终态列 → 新列；新列 → 终态列。
     */
    @Test
    void shouldAttachNewColumnToActiveWorkflows() throws Exception {
        WorkflowNode todo = new WorkflowNode();
        todo.setColumnId(10L);
        todo.setName("待办");
        todo.setNodeKey("col-10");
        WorkflowNode done = new WorkflowNode();
        done.setColumnId(20L);
        done.setName("已完成");
        done.setNodeKey("col-20");
        done.setIsTerminal(true);
        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(new ArrayList<>(List.of(todo, done)));
        config.setTransitions(new ArrayList<>());

        when(workflowMapper.selectList(any())).thenReturn(List.of(workflowWithConfig(config)));
        BoardColumn cTodo = column(10L, "待办", 0);
        cTodo.setIsTerminal(0);
        BoardColumn cDone = column(20L, "已完成", 1);
        cDone.setIsTerminal(1);
        BoardColumn cFresh = column(30L, "待验收", 2);
        cFresh.setIsTerminal(0);
        when(boardColumnMapper.selectList(any())).thenReturn(List.of(cTodo, cDone, cFresh));

        service().attachColumnToWorkflows(7L, cFresh);

        ArgumentCaptor<Workflow> captor = ArgumentCaptor.forClass(Workflow.class);
        verify(workflowMapper).updateById(captor.capture());
        WorkflowConfig saved = JSON.readValue(captor.getValue().getConfig(), WorkflowConfig.class);
        assertThat(saved.getNodes()).hasSize(3);
        assertThat(saved.getNodes().get(2).getColumnId()).isEqualTo(30L);
        // 非终态列双向（否则卡进了新列就回不去）、终态列只进不出
        assertThat(saved.getTransitions())
                .extracting(t -> t.getFromColumnId() + "->" + t.getToColumnId())
                .containsExactlyInAnyOrder("10->30", "30->10", "30->20");
    }

    /** 删列要清掉节点与连线（BUG-201），否则设计器上留一个点了没反应的幽灵节点 */
    @Test
    void shouldRemoveNodeAndTransitionsWhenColumnDetached() throws Exception {
        WorkflowNode a = new WorkflowNode();
        a.setColumnId(10L);
        a.setNodeKey("col-10");
        WorkflowNode b = new WorkflowNode();
        b.setColumnId(20L);
        b.setNodeKey("col-20");
        WorkflowNode c = new WorkflowNode();
        c.setColumnId(30L);
        c.setNodeKey("col-30");
        WorkflowTransition t1 = new WorkflowTransition();
        t1.setFromColumnId(10L);
        t1.setToColumnId(20L);
        WorkflowTransition t2 = new WorkflowTransition();
        t2.setFromColumnId(20L);
        t2.setToColumnId(30L);
        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(new ArrayList<>(List.of(a, b, c)));
        config.setTransitions(new ArrayList<>(List.of(t1, t2)));

        when(workflowMapper.selectList(any())).thenReturn(List.of(workflowWithConfig(config)));

        service().detachColumnFromWorkflows(7L, 20L);

        ArgumentCaptor<Workflow> captor = ArgumentCaptor.forClass(Workflow.class);
        verify(workflowMapper).updateById(captor.capture());
        WorkflowConfig saved = JSON.readValue(captor.getValue().getConfig(), WorkflowConfig.class);
        assertThat(saved.getNodes()).extracting(WorkflowNode::getColumnId).containsExactly(10L, 30L);
        assertThat(saved.getTransitions()).isEmpty();
    }

    /** 目标列不在工作流里时，报错要告诉用户去设计器接上，而不是含糊地说"不允许" */
    @Test
    void shouldTellUserWhenTargetColumnIsNotInWorkflow() {
        WorkflowNode a = new WorkflowNode();
        a.setColumnId(10L);
        a.setName("待办");
        WorkflowNode b = new WorkflowNode();
        b.setColumnId(20L);
        b.setName("进行中");
        WorkflowTransition t = new WorkflowTransition();
        t.setFromColumnId(10L);
        t.setToColumnId(20L);
        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(List.of(a, b));
        config.setTransitions(List.of(t));
        when(workflowMapper.selectOne(any())).thenReturn(workflowWithConfig(config));

        Issue issue = issue(10L, 30L);

        assertThatThrownBy(() -> service().validateTransition(issue, 10L, 30L, 100L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("还没接入工作流");
    }

    /** 两个节点（待办 10 / 进行中 20）+ 一条连线，够用了 */
    private WorkflowConfig twoNodeConfig() {
        WorkflowNode a = new WorkflowNode();
        a.setColumnId(10L);
        a.setName("待办");
        WorkflowNode b = new WorkflowNode();
        b.setColumnId(20L);
        b.setName("进行中");
        WorkflowTransition t = new WorkflowTransition();
        t.setFromColumnId(10L);
        t.setToColumnId(20L);
        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(List.of(a, b));
        config.setTransitions(List.of(t));
        return config;
    }

    /** 缺口统计（v2.22.28，BUG-203）：列头要能提前说"这列进不来也出不去" */
    @Test
    void shouldReportColumnsMissingFromActiveWorkflows() {
        WorkflowNode a = new WorkflowNode();
        a.setColumnId(10L);
        WorkflowNode b = new WorkflowNode();
        b.setColumnId(20L);
        WorkflowConfig taskConfig = new WorkflowConfig();
        taskConfig.setNodes(List.of(a, b));
        taskConfig.setTransitions(List.of());
        Workflow task = workflowWithConfig(taskConfig);
        task.setIssueType("TASK");

        WorkflowConfig bugConfig = new WorkflowConfig();
        bugConfig.setNodes(List.of(a));
        bugConfig.setTransitions(List.of());
        Workflow bug = workflowWithConfig(bugConfig);
        bug.setIssueType("BUG");

        when(workflowMapper.selectList(any())).thenReturn(List.of(task, bug));

        Map<Long, List<String>> missing = service().findColumnsMissingFromWorkflows(7L, List.of(10L, 20L, 30L));

        // 10 在两个工作流里都有 → 不在结果里
        assertThat(missing).doesNotContainKey(10L);
        assertThat(missing.get(20L)).containsExactly("BUG");
        assertThat(missing.get(30L)).containsExactlyInAnyOrder("TASK", "BUG");
    }

    /** 项目压根没工作流时不该报缺口：那时后端放行所有转换，报出来只是噪音 */
    @Test
    void shouldNotReportGapsWhenProjectHasNoWorkflow() {
        when(workflowMapper.selectList(any())).thenReturn(List.of());

        assertThat(service().findColumnsMissingFromWorkflows(7L, List.of(10L, 20L))).isEmpty();
    }

    private Workflow workflowWithConfig(WorkflowConfig config) {        try {
            Workflow wf = new Workflow();
            wf.setId(1L);
            wf.setProjectId(7L);
            wf.setIssueType("STORY");
            wf.setIsActive(1);
            wf.setIsDefault(0);
            wf.setConfig(JSON.writeValueAsString(config));
            return wf;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private SaveWorkflowRequest request() {
        WorkflowNode todo = new WorkflowNode();
        todo.setColumnId(10L);
        todo.setName("待办");
        todo.setIsTerminal(false);
        WorkflowNode done = new WorkflowNode();
        done.setColumnId(20L);
        done.setName("已完成");
        done.setIsTerminal(true);

        WorkflowTransition transition = new WorkflowTransition();
        transition.setFromColumnId(10L);
        transition.setToColumnId(20L);
        transition.setConditions(List.of());

        WorkflowConfig config = new WorkflowConfig();
        config.setNodes(List.of(todo, done));
        config.setTransitions(List.of(transition));

        SaveWorkflowRequest request = new SaveWorkflowRequest();
        request.setProjectId(7L);
        request.setIssueType("STORY");
        request.setName("新工作流");
        request.setConfig(config);
        return request;
    }

    private WorkflowService service() {
        return new WorkflowService(workflowMapper, boardColumnMapper, projectMapper, teamMemberMapper, userMapper,
                issueMapper, commentMapper, attachmentMapper,
                new AccessControlService(roleService, userMapper, teamMemberMapper));
    }

    private Workflow workflow() {
        return workflowWithConditions(List.of());
    }

    private Workflow workflowWithConditions(List<String> conditions) {
        WorkflowTransition transition = new WorkflowTransition();
        transition.setFromColumnId(10L);
        transition.setToColumnId(20L);
        transition.setConditions(conditions);

        WorkflowConfig config = new WorkflowConfig();
        config.setTransitions(List.of(transition));
        try {
            Workflow wf = new Workflow();
            wf.setId(1L);
            wf.setProjectId(7L);
            wf.setIssueType("STORY");
            wf.setIsActive(1);
            wf.setIsDefault(0);
            wf.setConfig(JSON.writeValueAsString(config));
            return wf;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Issue issue(Long fromColumnId, Long toColumnId) {
        Issue issue = new Issue();
        issue.setId(1L);
        issue.setProjectId(7L);
        issue.setType("STORY");
        issue.setColumnId(fromColumnId);
        issue.setReporterId(100L);
        return issue;
    }

    private BoardColumn column(String name) {
        BoardColumn column = new BoardColumn();
        column.setName(name);
        return column;
    }

    private BoardColumn column(Long id, String name, Integer sortOrder) {
        BoardColumn column = column(name);
        column.setId(id);
        column.setSortOrder(sortOrder);
        return column;
    }

    private Project project(Long id, Long ownerId) {
        Project project = new Project();
        project.setId(id);
        project.setTeamId(3L);
        project.setOwnerId(ownerId);
        return project;
    }

    private User user(Long id, String role) {
        User user = new User();
        user.setId(id);
        user.setUsername("user-" + id);
        user.setRole(role);
        return user;
    }
}
