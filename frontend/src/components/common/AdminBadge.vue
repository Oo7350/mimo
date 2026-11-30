<template>
  <!--
    管理员身份徽标（v2.19.8）。

    为什么单独做一个组件：以前"是不是管理员"在界面上完全没有痕迹 —— 顶栏只看得到用户名，
    管理员和普通成员长得一模一样，于是没人知道自己手里有哪些额外能力（全员任务流、验收、授权）。
    这里用一个可复用的小徽标把它标出来，尺寸可调，语言统一。

    设计：盾牌 = 权限；琥珀色是"金标"语义，和青蓝的品牌色区分开，一眼能认出"这人权限不一样"。
    不做常驻动画（满屏闪烁的管理界面属于噪音），v2.22.5 把那道"入场微光"也去掉了——
    它看起来像渲染出错，还会把父元素的 scrollWidth 撑大，让布局探针误报。
  -->
  <span
    :class="['admin-badge', `admin-badge--${size}`, { 'admin-badge--quiet': quiet }]"
    :title="title"
  >
    <svg class="admin-badge__icon" viewBox="0 0 16 16" fill="none" aria-hidden="true">
      <path
        d="M8 1.4 3 3.3v4.2c0 3 2 5.6 5 7.1 3-1.5 5-4.1 5-7.1V3.3L8 1.4Z"
        stroke="currentColor"
        stroke-width="1.3"
        stroke-linejoin="round"
      />
      <path d="m5.9 7.9 1.5 1.5 2.7-3" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" />
    </svg>
    <span v-if="!iconOnly" class="admin-badge__text">{{ label }}</span>
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    /** 徽标文字，默认「管理员」；团队管理员建议传「团队管理员」 */
    label?: string
    size?: 'small' | 'medium' | 'large'
    /** 只显示图标（顶栏窄屏、头像角标场景） */
    iconOnly?: boolean
    /** 低调模式：不带渐变底，只留描边色，适合列表里大量出现 */
    quiet?: boolean
  }>(),
  { label: '管理员', size: 'small', iconOnly: false, quiet: false },
)

const size = computed(() => props.size)
const label = computed(() => props.label)
const iconOnly = computed(() => props.iconOnly)
const quiet = computed(() => props.quiet)
const title = computed(() => `${label.value}：可以查看全员任务流、处理验收与审批`)
</script>

<style scoped lang="scss">
/* v2.22.5 重做：
   ① 以前 small 只有 16px 高（font 12 / line-height 12 + 上下各 1px 内边距），配 40px 的头像就是一张"贴纸"，
      而且 `line-height` 比字号还小，中文的上下沿会被切掉一点——这就是用户说的"管理员标签渲染错误"。
      现在三档都按 1.35 倍行高给足高度（22 / 25 / 28px）。
   ② 去掉入场那道"微光扫过"（`::after` + translateX 动画）：满屏闪一下更像渲染出错，而且它会把
      父元素的 `scrollWidth` 撑大 77px，让布局探针误报"徽标被截"。
   ③ 颜色全部走 --badge-admin-* token，暗色主题不再靠"看起来还行"。
   ④ `flex: 0 0 auto`：徽标在 flex 行里不容许被挤扁（顶栏、成员列都可能挤）。 */
.admin-badge {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  gap: var(--space-1);
  border-radius: var(--radius-pill);
  font-weight: 700;
  letter-spacing: 0.01em;
  white-space: nowrap;
  color: var(--badge-admin-fg);
  background: var(--badge-admin-bg);
  border: 1px solid var(--badge-admin-border);
  box-shadow: var(--badge-admin-shadow);

  &__icon {
    width: 1em;
    height: 1em;
    flex: 0 0 auto;
  }

  /* 以前只有 `&__icon`，文字节点没有任何规则，行高完全继承父级——父级一改 font-size 就露馅 */
  &__text {
    line-height: inherit;
    letter-spacing: inherit;
  }

  &--small {
    font-size: 12px;
    line-height: 16px;
    padding: 2px 8px 2px 6px;
  }

  &--medium {
    font-size: 12.5px;
    line-height: 17px;
    padding: 3px 10px 3px 7px;
  }

  &--large {
    font-size: 13px;
    line-height: 18px;
    padding: 4px 12px 4px 9px;
  }

  /* 低调模式：只留描边和浅底，适合列表里大量出现（文字色用 --color-warning，暗色下不会糊） */
  &--quiet {
    background: var(--bg-warning-soft);
    border-color: var(--badge-admin-border);
    color: var(--color-warning);
    box-shadow: none;
  }
}
</style>
