/**
 * mock-web.js —— 本地模拟被测 Web 站点，供 UI 自动化用例稳定复现
 * 用法: node mock-web.js [port]   （默认 9092，避开 regression-p0 占用 9091 的 webhook 监听端口）
 * 路由:
 *   GET /                   -> 302 跳转 /login
 *   GET /login              -> 登录页：input#username / input#password / button#submit / div#result
 *   GET /list?user=xxx      -> 列表页：span#welcome / table#users / a.detail 链接（登录后跳转目标）
 *   GET /detail?id=n        -> 详情页：input#userId(value) / span#userName / span#userRole
 *   GET /api/token?user=x   -> JSON 接口：{"code":0,"data":{"token":"mock-token-123","user":x}}
 *                             供「接口前置 + 提取变量」演示（UI 步骤用 {{token}} 引用）
 *
 * 说明：页面内的中文文案与元素 id 与验收用例一一对应，便于断言演示：
 *   - element_exists  #welcome
 *   - text_exists     欢迎
 *   - element_text    #welcome 包含 欢迎
 *   - element_attr    #userId   value 等于 1
 *   - page_url        /list
 *   - page_title      列表页
 */
const http = require('http')

const port = Number(process.argv[2] || 9092)

const USERS = [
  { id: 1, name: '张三', role: '管理员' },
  { id: 2, name: '李四', role: '开发' },
  { id: 3, name: '王五', role: '测试' }
]

const PAGE_STYLE = `
  body { font-family: "Microsoft YaHei", Arial, sans-serif; margin: 40px; }
  input, button { font-size: 14px; padding: 6px 8px; margin: 4px 0; }
  table { border-collapse: collapse; margin-top: 12px; }
  th, td { border: 1px solid #ccc; padding: 6px 14px; }
  .done { color: #2e7d32; } .fail { color: #c62828; }
`

function layout (title, body) {
  return `<!DOCTYPE html>
<html lang="zh-CN">
<head><meta charset="utf-8"><title>${title}</title><style>${PAGE_STYLE}</style></head>
<body>${body}</body>
</html>`
}

function loginPage () {
  return layout('登录 - Mock 被测站点', `
<h1>欢迎登录</h1>
<form id="loginForm" onsubmit="return doLogin()">
  <div><input id="username" name="username" placeholder="用户名" /></div>
  <div><input id="password" name="password" type="password" placeholder="密码" /></div>
  <button id="submit" type="submit">提交</button>
</form>
<div id="result"></div>
<script>
  function doLogin () {
    var username = document.getElementById('username').value.trim()
    var result = document.getElementById('result')
    if (!username) {
      result.textContent = '用户名不能为空'
      result.className = 'fail'
      return false
    }
    result.textContent = '登录成功'
    result.className = 'done'
    setTimeout(function () {
      location.href = '/list?user=' + encodeURIComponent(username)
    }, 200)
    return false
  }
</script>`)
}

function listPage (user) {
  const rows = USERS.map(u => `<tr>
    <td>${u.id}</td><td>${u.name}</td><td>${u.role}</td>
    <td><a class="detail" href="/detail?id=${u.id}">详情</a></td>
  </tr>`).join('')
  return layout('列表页 - Mock 被测站点', `
<h1>用户列表</h1>
<span id="welcome">欢迎，${user || '访客'}</span>
<span id="loading">加载完成</span>
<table id="users">
  <thead><tr><th>ID</th><th>姓名</th><th>角色</th><th>操作</th></tr></thead>
  <tbody>${rows}</tbody>
</table>`)
}

function detailPage (id) {
  const user = USERS.find(u => u.id === id) || USERS[0]
  return layout('详情页 - Mock 被测站点', `
<h1>用户详情</h1>
<input id="userId" value="${user.id}" readonly />
<span id="userName">${user.name}</span>
<span id="userRole">${user.role}</span>
<p><a id="back" href="/list?user=访客">返回列表</a></p>`)
}

function send (res, status, contentType, body) {
  res.writeHead(status, { 'Content-Type': contentType + '; charset=utf-8' })
  res.end(body)
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url, `http://localhost:${port}`)
  const path = url.pathname
  if (path === '/' ) {
    res.writeHead(302, { Location: '/login' })
    return res.end()
  }
  if (path === '/login') {
    return send(res, 200, 'text/html', loginPage())
  }
  if (path === '/list') {
    return send(res, 200, 'text/html', listPage(url.searchParams.get('user')))
  }
  if (path === '/detail') {
    return send(res, 200, 'text/html', detailPage(Number(url.searchParams.get('id') || 1)))
  }
  if (path === '/api/token') {
    return send(res, 200, 'application/json', JSON.stringify({
      code: 0,
      data: { token: 'mock-token-123', user: url.searchParams.get('user') || 'admin' }
    }))
  }
  return send(res, 404, 'text/html', layout('404', '<h1>页面不存在</h1>'))
})

server.listen(port, () => {
  console.log(`mock-web 被测站点已启动: http://localhost:${port}  (登录页 /login，列表页 /list，详情页 /detail?id=1)`)
})
