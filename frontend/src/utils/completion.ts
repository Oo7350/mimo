import { h } from "vue"
import { ElMessageBox } from "element-plus"
import { getCompletionOptions } from "@/api/board"

// 由服务端过滤工作流、验收与缺陷状态。选择期间规则可能变化，保存时会再次校验。
export async function chooseCompletionColumn(issueId: number, reportInline?: (text:string)=>void): Promise<number | null> {
  const { data } = await getCompletionOptions(issueId, reportInline)
  if (!data.length) throw new Error("当前没有可用的完成列")
  if (data.length === 1) return data[0].id

  let selected = data[0].id
  const message = h("div", { role: "radiogroup", "aria-label": "完成后所在列" },
    data.map(col => h("label", { style: { display: "flex", alignItems: "center", minHeight: "36px", gap: "8px" } }, [
      h("input", {
        type: "radio", name: "completion-column", checked: col.id === selected,
        onChange: () => { selected = col.id },
      }), col.name,
    ])))
  const confirmed = await ElMessageBox.confirm(message, "选择完成后所在的列", {
    confirmButtonText: "确定", cancelButtonText: "取消",
  }).catch(() => null)
  return confirmed ? selected : null
}
