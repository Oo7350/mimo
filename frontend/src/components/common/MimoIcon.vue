<script setup lang="ts">
/**
 * 自有 SVG 图标渲染器（`frontend/src/assets/icons/`）。
 *
 * 为什么不用 `vite-svg-loader`：那个插件要新增一条前端依赖；而 Vite 自带的
 * `import.meta.glob(..., { query: "?raw" })` 已经能把 SVG 源码在构建时打进来，
 * 我们把源码塞进 DOM，得到的就是**真的 `<svg>` 元素**——颜色走 `currentColor`、
 * 亮/暗主题跟着文字色走、`aria-hidden` 与对比度测量都和普通 DOM 一样，
 * 不需要第二套深色图，也不会像 `<img>` / `mask-image` 那样把颜色焊死。
 *
 * 用法：
 *   <MimoIcon name="nav-board" />          <!-- 默认 18px，侧边栏用 -->
 *   <MimoIcon name="state-alert" :size="16" />
 *
 * 名字就是 `assets/icons/` 下的文件名（不含 `.svg`）。名字写错时渲染为空并保持原位
 * （**不打印日志**：控制台噪声会被 `e2e/console-clean.mjs` 判红）。
 */
import { computed } from "vue";

const props = withDefaults(defineProps<{ name: string; size?: number }>(), { size: 18 });

// 用相对路径写 glob：键名就是 `../../assets/icons/xxx.svg`，拼接时可预测。
const files = import.meta.glob("../../assets/icons/*.svg", {
  query: "?raw",
  import: "default",
  eager: true,
}) as Record<string, string>;

const markup = computed(() => files[`../../assets/icons/${props.name}.svg`] ?? "");
const box = computed(() => `${props.size}px`);
</script>

<template>
  <!-- eslint-disable-next-line vue/no-v-html -- 内容来自本仓库的静态 SVG 文件，不是用户输入 -->
  <span class="mimo-icon" :style="{ width: box, height: box }" aria-hidden="true" v-html="markup" />
</template>

<style scoped>
.mimo-icon {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  line-height: 1;
  vertical-align: -0.15em;
}

.mimo-icon :deep(svg) {
  display: block;
  width: 100%;
  height: 100%;
}
</style>
