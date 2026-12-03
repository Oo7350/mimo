package com.mimo.support;

import com.mimo.entity.Issue;
import com.mimo.entity.Project;
import com.mimo.entity.Sprint;
import com.mimo.mapper.IssueMapper;
import com.mimo.mapper.ProjectMapper;
import com.mimo.mapper.SprintMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 「同一行只取一次」的三条不能破的约定（v2.22.12）。
 *
 * <p>背景：带参数的诊断脚本量出四个接口里同一行被取了两次——Controller 为了鉴权先取一次，
 * Service 组装返回体又取一次。缓存能把它压成一次，但**缓存本身**会带来两个新风险，
 * 所以这里钉死：
 * <ol>
 *   <li>同一请求内同一个 id 只查一次（收益就是这个）</li>
 *   <li>换了 id 就是另一行，答案不能串（串了就是数据泄漏/显示错人）</li>
 *   <li>写入路径清过之后必须重新查（否则"先改后读"拿到旧值）</li>
 *   <li>没有请求上下文就不缓存（定时任务 / WebSocket / 单测里没有失效时机）</li>
 * </ol>
 */
@ExtendWith(MockitoExtension.class)
class RowCachesTest {

    @Mock
    private ProjectMapper projectMapper;
    @Mock
    private SprintMapper sprintMapper;
    @Mock
    private IssueMapper issueMapper;

    @BeforeEach
    void setUp() {
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void sameIdShouldHitMapperOnlyOncePerRequest() {
        Project project = new Project();
        project.setId(7L);
        when(projectMapper.selectById(7L)).thenReturn(project);

        assertThat(RowCaches.project(projectMapper, 7L)).isSameAs(project);
        assertThat(RowCaches.project(projectMapper, 7L)).isSameAs(project);

        verify(projectMapper, times(1)).selectById(7L);
    }

    @Test
    void differentIdsAreDifferentQuestions() {
        when(projectMapper.selectById(7L)).thenReturn(new Project());
        when(projectMapper.selectById(8L)).thenReturn(new Project());

        RowCaches.project(projectMapper, 7L);
        RowCaches.project(projectMapper, 8L);

        verify(projectMapper, times(1)).selectById(7L);
        verify(projectMapper, times(1)).selectById(8L);
    }

    @Test
    void sprintAndIssueAreCachedTheSameWay() {
        when(sprintMapper.selectById(3L)).thenReturn(new Sprint());
        when(issueMapper.selectById(9L)).thenReturn(new Issue());

        RowCaches.sprint(sprintMapper, 3L);
        RowCaches.sprint(sprintMapper, 3L);
        RowCaches.issue(issueMapper, 9L);
        RowCaches.issue(issueMapper, 9L);

        verify(sprintMapper, times(1)).selectById(3L);
        verify(issueMapper, times(1)).selectById(9L);
    }

    @Test
    void missingRowIsAlsoRemembered() {
        when(projectMapper.selectById(404L)).thenReturn(null);

        assertThat(RowCaches.project(projectMapper, 404L)).isNull();
        assertThat(RowCaches.project(projectMapper, 404L)).isNull();

        verify(projectMapper, times(1)).selectById(404L);
    }

    @Test
    void writeInsideSameRequestMustSeeFreshRow() {
        Project before = new Project();
        before.setId(7L);
        before.setName("改之前");
        Project after = new Project();
        after.setId(7L);
        after.setName("改之后");
        when(projectMapper.selectById(7L)).thenReturn(before, after);

        assertThat(RowCaches.project(projectMapper, 7L).getName()).isEqualTo("改之前");

        // 写入路径的约定：改完数据立刻清行缓存
        RowCaches.invalidateAll();

        assertThat(RowCaches.project(projectMapper, 7L).getName()).isEqualTo("改之后");
        verify(projectMapper, times(2)).selectById(7L);
    }

    @Test
    void withoutRequestContextEveryCallHitsMapper() {
        RequestContextHolder.resetRequestAttributes();
        when(projectMapper.selectById(7L)).thenReturn(new Project());

        RowCaches.project(projectMapper, 7L);
        RowCaches.project(projectMapper, 7L);

        // 没有请求边界就没有"请求结束"这个失效时机，宁可每次现查
        verify(projectMapper, times(2)).selectById(7L);
    }

    @Test
    void nullIdIsNotAQuery() {
        assertThat(RowCaches.project(projectMapper, null)).isNull();
        assertThat(RowCaches.sprint(sprintMapper, null)).isNull();
        assertThat(RowCaches.issue(issueMapper, null)).isNull();
        verify(projectMapper, times(0)).selectById((Long) null);
    }
}
