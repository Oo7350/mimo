import request from '@/api/request'

/**
 * 导出任务列表（真正的文件下载）。
 *
 * v2.22.34 / BUG-220：这里原来是 `const blob = res as unknown as Blob` —— 把**整个 AxiosResponse**
 * 当成 Blob 交给了 `URL.createObjectURL`，浏览器直接抛
 * `Failed to execute 'createObjectURL' on 'URL': Overload resolution failed`。
 * 结果是：点「导出」会真的发出请求、也真的拿到 200，但**文件从来下载不下来**，
 * 用户看到的是一句浏览器内部报错（三种格式全一样）。
 *
 * 现在的做法：
 * 1. 文件在 `res.data` 里（拦截器对 blob 响应原样返回整个 response）；
 * 2. 靠 `Content-Disposition: attachment` 认"这真的是个文件"；没有它就把响应体当错误读出来抛出去，
 *    **绝不再把错误 JSON 存成一个 `.csv` 文件**（那是最难查的一种"界面撒谎"）；
 * 3. 失败时抛 Error，调用方 `onExport` 的 catch 会弹提示。
 */
export async function exportIssues(projectId: number, format: 'xlsx' | 'csv' | 'json' = 'xlsx') {
  const res: any = await request.get('/data-port/issues/export', {
    params: { projectId, format },
    responseType: 'blob',
  })
  const blob: Blob | undefined = res?.data
  if (!blob || typeof blob.size !== "number") {
    throw new Error("导出失败：没有拿到文件内容")
  }
  // 「这是不是真的文件」看 Content-Disposition：后端每种格式都会带 attachment。
  // 不能只看 content-type —— json 格式导出本来就是 application/json，
  // 一律当错误会把「导出 JSON」这个正常功能打死（改这行前先看这条注释）。
  const disposition = String(res?.headers?.["content-disposition"] || "")
  if (!/attachment/i.test(disposition)) {
    let msg = ""
    try {
      msg = JSON.parse(await blob.text())?.message || ""
    } catch {
      /* 不是 JSON 就报通用话 */
    }
    throw new Error(msg || "导出失败：服务端返回的是错误信息，不是文件")
  }
  const stamp = new Date().toISOString().slice(0, 10)
  const filename = `issues-${projectId}-${stamp}.${format}`
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.rel = 'noopener'
  document.body.appendChild(a)
  a.click()
  a.remove()
  // 立刻 revoke 会让部分浏览器来不及取数据，等一拍再释放
  setTimeout(() => URL.revokeObjectURL(url), 1000)
  return filename
}

/** 批量导入任务（Excel/CSV） */
export function importIssues(projectId: number, file: File) {
  const form = new FormData()
  form.append('file', file)
  return request.post(`/data-port/issues/import?projectId=${projectId}`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 60000,
  })
}
