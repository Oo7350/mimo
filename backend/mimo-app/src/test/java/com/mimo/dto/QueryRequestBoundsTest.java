package com.mimo.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分页参数的边界（v2.22.33 / BUG-218）。
 *
 * <p>来历：`POST /api/issues/query` 的 `page` / `size` 之前**只有默认值、没有任何约束**，实测
 * <ul>
 *   <li>`{"size":100000}` → 整表 522 行 / 231 620 字节一次拉回内存；</li>
 *   <li>`{"size":-1}` → MyBatis-Plus 把负数当成"不分页"，同样全表；</li>
 *   <li>`{"size":null}` / `{"page":null}` → 自动拆箱 NPE → 500「服务器内部错误」。</li>
 * </ul>
 * 现在改成：越界与为空都在进库之前被拒（400 + 一句人能看懂的话）。
 *
 * <p>这个测试只测"约束本身"，不启 Spring：它保证的是**注解没被人删掉**。
 * 端到端的效果由 `e2e/bounds-guard.mjs` 在真接口上量。
 */
class QueryRequestBoundsTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<String> violations(Integer page, Integer size) {
        IssueDTO.QueryRequest req = new IssueDTO.QueryRequest();
        req.setPage(page);
        req.setSize(size);
        return validator.validate(req).stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.toSet());
    }

    @Test
    @DisplayName("默认值与边界内的值都合法（含上界 200 本身）")
    void acceptsValidBounds() {
        assertEquals(Set.of(), violations(1, 20), "默认 page=1 / size=20 必须合法");
        assertEquals(Set.of(), violations(1, 200), "size=200 是上界本身，必须放行");
        assertEquals(Set.of(), violations(1, 1), "size=1 是下界本身，必须放行");
        assertEquals(Set.of(), violations(999, 200), "页码大不是错（只是查不到数据）");
    }

    @Test
    @DisplayName("size 超过 200 被拒（以前这里能一次拉全表）")
    void rejectsOversizePage() {
        assertTrue(violations(1, 201).stream().anyMatch(m -> m.contains("size 最大 200")),
                "size=201 应该被 @Max 拒掉，实际：" + violations(1, 201));
        assertTrue(violations(1, 100000).stream().anyMatch(m -> m.contains("size 最大 200")),
                "size=100000 应该被拒，实际：" + violations(1, 100000));
    }

    @Test
    @DisplayName("size=-1 与 size=0 被拒（MP 会把负数当成「不分页」）")
    void rejectsNonPositiveSize() {
        assertTrue(violations(1, -1).stream().anyMatch(m -> m.contains("size 至少 1")),
                "size=-1 应该被拒，实际：" + violations(1, -1));
        assertTrue(violations(1, 0).stream().anyMatch(m -> m.contains("size 至少 1")),
                "size=0 应该被拒，实际：" + violations(1, 0));
    }

    @Test
    @DisplayName("page 从 1 开始：0 与负数被拒")
    void rejectsNonPositivePage() {
        assertTrue(violations(0, 20).stream().anyMatch(m -> m.contains("page 从 1 开始")),
                "page=0 应该被拒，实际：" + violations(0, 20));
        assertTrue(violations(-5, 20).stream().anyMatch(m -> m.contains("page 从 1 开始")),
                "page=-5 应该被拒，实际：" + violations(-5, 20));
    }

    @Test
    @DisplayName("显式传 null 被拒（以前是拆箱 NPE → 500）")
    void rejectsExplicitNull() {
        assertTrue(violations(1, null).stream().anyMatch(m -> m.contains("size 不能为空")),
                "size=null 应该被拒，实际：" + violations(1, null));
        assertTrue(violations(null, 20).stream().anyMatch(m -> m.contains("page 不能为空")),
                "page=null 应该被拒，实际：" + violations(null, 20));
    }
}
