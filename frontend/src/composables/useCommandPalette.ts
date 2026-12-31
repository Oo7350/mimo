import { ref } from 'vue'

const visible = ref(false)

function onKeydown(e: KeyboardEvent) {
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
    e.preventDefault()
    if (e.repeat || e.isComposing) return
    if (!visible.value && [...document.querySelectorAll<HTMLElement>('.el-dialog, .el-message-box')].some(el => el.getClientRects().length)) return
    visible.value = !visible.value
  }
}

if (typeof document !== 'undefined') {
  document.addEventListener('keydown', onKeydown)
}

export function useCommandPalette() {
  function open() {
    visible.value = true
  }

  function close() {
    visible.value = false
  }

  function toggle() {
    visible.value = !visible.value
  }

  return { visible, open, close, toggle }
}
