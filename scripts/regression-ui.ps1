param(
    [string]$Base = 'http://127.0.0.1:8081',
    [string]$MockBase = 'http://127.0.0.1:9092',
    [string]$OutFile = 'E:\GuaduationProject\files\测试\ui-regression-result.json'
)
# UI 自动化模块接口回归：覆盖设计文档 v3 表 11 的 A-1 ~ A-12
# 依赖：
#   1. 后端 8081 运行中
#   2. 本地被测站点运行中：node scripts/mock-web.js（默认 9092）
#   3. 本机已安装 Chrome（驱动由 Selenium 内置 Selenium Manager 自动匹配并缓存）
$ErrorActionPreference = 'Continue'
$base = $Base
$mockBase = $MockBase
$ts = Get-Date -Format 'yyyyMMddHHmmss'
$results = New-Object System.Collections.ArrayList

function Add-Result([string]$key, [string]$name, [string]$status, [string]$detail) {
    [void]$results.Add([pscustomobject]@{ key = $key; name = $name; status = $status; detail = $detail })
    $mark = if ($status -eq 'PASS') { 'PASS' } else { 'FAIL' }
    Write-Host ("[{0}] {1} | {2} | {3}" -f $mark, $key, $name, $detail)
}

function Invoke-Json($method, $path, $headers, $body) {
    $params = @{ Uri = "$base$path"; Method = $method; Headers = $headers; TimeoutSec = 30 }
    if ($body) {
        $params.ContentType = 'application/json; charset=utf-8'
        $params.Body = [Text.Encoding]::UTF8.GetBytes($body)
    }
    return Invoke-RestMethod @params
}

# UI 执行串行且含浏览器启动，超时给足
function Wait-Execution($execId, $auth, [int]$timeoutSec = 180) {
    $state = $null
    $deadline = (Get-Date).AddSeconds($timeoutSec)
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Milliseconds 1000
        $state = Invoke-Json 'Get' "/api/executions/$execId" $auth $null
        if ($state.data.status -eq 1) { break }
    }
    return $state
}

function Get-DetailId($execId, $auth) {
    $page = Invoke-Json 'Get' "/api/executions/$execId/details?page=1&size=10" $auth $null
    return $page.data.records[0].id
}

function Get-StepResults($execId, $detailId, $auth) {
    return @((Invoke-Json 'Get' "/api/executions/$execId/details/$detailId/steps" $auth $null).data)
}

# 截图路径形如 /uploads/ui-screenshot/202609/3/step-4.png，去掉 /uploads 前缀后按后端工作目录定位
function Resolve-ScreenshotPath([string]$relative) {
    if (-not $relative) { return $null }
    $suffix = $relative -replace '^/uploads/', ''
    return Join-Path 'E:\GuaduationProject\APIGenTest\backend\uploads' ($suffix -replace '/', '\')
}

# ============ 登录 + 项目/环境准备 ============
try {
    $login = Invoke-Json 'Post' '/api/auth/login' @{} (@{ username = 'admin'; password = 'admin123' } | ConvertTo-Json -Compress)
    $auth = @{ Authorization = "Bearer $($login.data.token)" }
    Add-Result 'ui_login' 'UI 回归-管理员登录' 'PASS' 'admin ok'
} catch { Write-Host 'FATAL: login failed'; exit 1 }

$projId = $null
$secondProjId = $null
$envId = $null
$taskIds = New-Object System.Collections.ArrayList

try {
    $projId = (Invoke-Json 'Post' '/api/projects' $auth (@{ name = "UIReg$ts"; description = 'UI 自动化模块回归' } | ConvertTo-Json -Compress)).data.id
    $envId = (Invoke-Json 'Post' "/api/projects/$projId/environments" $auth (@{ name = 'Mock 被测站点'; baseUrl = $mockBase; variables = '{}' } | ConvertTo-Json -Compress)).data.id
    Add-Result 'ui_setup' 'UI 回归-项目与环境准备' 'PASS' "projectId=$projId envId=$envId mock=$mockBase"
} catch { Add-Result 'ui_setup' 'UI 回归-项目与环境准备' 'FAIL' $_.Exception.Message }

# 被测站点可用性前置校验：站点未启动时后续用例无意义
try {
    $probe = Invoke-WebRequest -Uri "$mockBase/login" -UseBasicParsing -TimeoutSec 5
    Add-Result 'ui_mock_web' '前置-被测站点可用' $(if ($probe.StatusCode -eq 200) { 'PASS' } else { 'FAIL' }) "$mockBase/login -> $($probe.StatusCode)"
} catch {
    Add-Result 'ui_mock_web' '前置-被测站点可用' 'FAIL' "请先启动 node scripts/mock-web.js：$($_.Exception.Message)"
    $projId = $null
}

if ($projId) {
    # ============ A-1 元素库 CRUD（三种定位方式） ============
    try {
        function New-Element($name, $type, $value, $page, $desc) {
            return (Invoke-Json 'Post' '/api/ui/elements' $auth (@{
                projectId = $projId; name = $name; pageUrl = $page; locatorType = $type
                locatorValue = $value; description = $desc; status = 1
            } | ConvertTo-Json -Compress)).data
        }
        $eUser = New-Element '用户名输入框' 'css' '#username' '/login' '登录页用户名'
        $ePwd = New-Element '密码输入框' 'css' '#password' '/login' '登录页密码'
        $eSubmit = New-Element '提交按钮' 'css' '#submit' '/login' '登录页提交按钮'
        $eResult = New-Element '登录结果提示' 'xpath' "//div[@id='result']" '/login' '登录结果容器'
        $eWelcome = New-Element '欢迎语' 'css' '#welcome' '/list' '列表页欢迎语'
        $eUsers = New-Element '用户表格' 'css' '#users' '/list' '列表页用户表格'
        $eListTitle = New-Element '列表页标题' 'text' '用户列表' '/list' '文本定位示例'
        $allElements = @($eUser, $ePwd, $eSubmit, $eResult, $eWelcome, $eUsers, $eListTitle)
        $types = @($allElements | ForEach-Object { $_.locatorType } | Sort-Object -Unique) -join ','

        $list = Invoke-Json 'Get' "/api/projects/$projId/ui/elements?page=1&size=50" $auth $null
        $kw = Invoke-Json 'Get' "/api/projects/$projId/ui/elements?keyword=欢迎语&page=1&size=50" $auth $null
        $upd = Invoke-Json 'Put' "/api/ui/elements/$($eUsers.id)" $auth (@{
            projectId = $projId; name = '用户表格'; pageUrl = '/list'; locatorType = 'css'
            locatorValue = '#users'; description = '列表页用户表格（已编辑）'; status = 1
        } | ConvertTo-Json -Compress)
        $okCrud = ($allElements | Where-Object { $_.id -gt 0 }).Count -eq 7 -and $types -eq 'css,text,xpath' `
            -and $list.data.total -eq 7 -and $kw.data.total -eq 1 -and $upd.data.description -like '*已编辑*'
        Add-Result 'A-1' 'A-1 元素库 CRUD' ($(if ($okCrud) { 'PASS' } else { 'FAIL' })) `
            "elements=7 types=[$types] list=$($list.data.total) keyword=$($kw.data.total) updated=$($upd.data.description)"
    } catch { Add-Result 'A-1' 'A-1 元素库 CRUD' 'FAIL' $_.Exception.Message }

    # ============ A-2 元素名称唯一（同项目重复 -> 40002；不同项目可同名） ============
    try {
        $dup = Invoke-Json 'Post' '/api/ui/elements' $auth (@{
            projectId = $projId; name = '欢迎语'; locatorType = 'css'; locatorValue = '#welcome'; status = 1
        } | ConvertTo-Json -Compress)
        $secondProjId = (Invoke-Json 'Post' '/api/projects' $auth (@{ name = "UIRegSecond$ts"; description = 'A-2 同名验证' } | ConvertTo-Json -Compress)).data.id
        $other = Invoke-Json 'Post' '/api/ui/elements' $auth (@{
            projectId = $secondProjId; name = '欢迎语'; locatorType = 'css'; locatorValue = '#welcome'; status = 1
        } | ConvertTo-Json -Compress)
        $okUnique = $dup.code -eq 40002 -and $other.code -eq 0
        Add-Result 'A-2' 'A-2 元素名称唯一' ($(if ($okUnique) { 'PASS' } else { 'FAIL' })) `
            "sameProjectCode=$($dup.code) otherProjectCode=$($other.code)"
    } catch { Add-Result 'A-2' 'A-2 元素名称唯一' 'FAIL' $_.Exception.Message }

    # ============ A-3 场景步骤保存（顺序与内容完全一致） ============
    $scnId = $null
    try {
        $scn = Invoke-Json 'Post' '/api/ui/scenarios' $auth (@{
            projectId = $projId; environmentId = $envId; name = '登录并查看列表'; description = 'A-3/A-4 主用例'; status = 1
        } | ConvertTo-Json -Compress)
        $scnId = $scn.data.id
        $steps = @(
            @{ seq = 1; name = '打开登录页'; stepType = 'navigate'; params = @{ url = '/login' } },
            @{ seq = 2; name = '校验结果容器'; stepType = 'assert'; elementId = $eResult.id; asserts = @(@{ type = 'element_exists' }) },
            @{ seq = 3; name = '输入用户名'; stepType = 'input'; elementId = $eUser.id; params = @{ value = 'admin' } },
            @{ seq = 4; name = '输入密码'; stepType = 'input'; elementId = $ePwd.id; params = @{ value = '123456' } },
            @{ seq = 5; name = '点击提交'; stepType = 'click'; elementId = $eSubmit.id },
            @{ seq = 6; name = '等待欢迎语'; stepType = 'wait'; elementId = $eWelcome.id; params = @{ mode = 'element'; timeoutMs = 10000 } },
            @{ seq = 7; name = '断言跳转列表页'; stepType = 'assert'; asserts = @(@{ type = 'page_url'; op = 'contains'; expected = '/list' }) },
            @{ seq = 8; name = '断言欢迎文案'; stepType = 'assert'; asserts = @(@{ type = 'text_exists'; expected = '欢迎' }) },
            @{ seq = 9; name = '断言欢迎语文本'; stepType = 'assert'; elementId = $eWelcome.id; asserts = @(@{ type = 'element_text'; op = 'contains'; expected = '欢迎' }) },
            @{ seq = 10; name = '断言用户表格存在'; stepType = 'assert'; elementId = $eUsers.id; asserts = @(@{ type = 'element_exists' }) },
            @{ seq = 11; name = '断言文本定位元素'; stepType = 'assert'; elementId = $eListTitle.id; asserts = @(@{ type = 'element_exists' }) },
            @{ seq = 12; name = '断言页面标题'; stepType = 'assert'; asserts = @(@{ type = 'page_title'; op = 'contains'; expected = '列表页' }) }
        )
        $saved = Invoke-Json 'Put' "/api/ui/scenarios/$scnId/steps" $auth (@{ steps = $steps } | ConvertTo-Json -Compress -Depth 8)
        $detail = Invoke-Json 'Get' "/api/ui/scenarios/$scnId" $auth $null
        $back = @($detail.data.steps)
        $seqOk = (($back | ForEach-Object { $_.seq }) -join ',') -eq ((1..12) -join ',')
        $contentOk = $back[4].stepType -eq 'click' -and $back[4].elementId -eq $eSubmit.id `
            -and $back[7].asserts[0].expected -eq '欢迎' -and $back[11].asserts[0].type -eq 'page_title'
        $config = $detail.data.config
        $okSave = $saved.data.Count -eq 12 -and $back.Count -eq 12 -and $seqOk -and $contentOk `
            -and $config.browser -eq 'chrome' -and $config.headless -eq $true -and $config.stepTimeoutMs -eq 15000
        Add-Result 'A-3' 'A-3 场景步骤保存' ($(if ($okSave) { 'PASS' } else { 'FAIL' })) `
            "steps=$($back.Count) seq=[$seqOk] configMerged=$($config.stepTimeoutMs)"
    } catch { Add-Result 'A-3' 'A-3 场景步骤保存' 'FAIL' $_.Exception.Message }

    # ============ A-4 场景执行通过 + 步骤明细完整 ============
    if ($scnId) {
        try {
            $run = Invoke-Json 'Post' "/api/ui/scenarios/$scnId/run" $auth $null
            $execId = $run.data.executionId
            $summary = Wait-Execution $execId $auth
            $detailId = Get-DetailId $execId $auth
            $stepResults = Get-StepResults $execId $detailId $auth
            $failedSteps = @($stepResults | Where-Object { $_.status -ne 1 })
            $detailPage = Invoke-Json 'Get' "/api/executions/$execId/details?page=1&size=10" $auth $null
            $d0 = $detailPage.data.records[0]
            $okRun = $summary.data.status -eq 1 -and $summary.data.execType -eq 2 -and $summary.data.passed -eq 1 `
                -and $summary.data.failed -eq 0 -and $stepResults.Count -eq 12 -and $failedSteps.Count -eq 0 `
                -and $d0.scenarioId -eq $scnId -and $d0.scenarioName -eq '登录并查看列表' -and $summary.data.detailCount -eq 1
            Add-Result 'A-4' 'A-4 场景执行通过' ($(if ($okRun) { 'PASS' } else { 'FAIL' })) `
                "execId=$execId execType=$($summary.data.execType) passed=$($summary.data.passed) steps=$($stepResults.Count) failedSteps=$($failedSteps.Count) duration=$($summary.data.durationMs)ms"
        } catch { Add-Result 'A-4' 'A-4 场景执行通过' 'FAIL' $_.Exception.Message }
    }

    # ============ A-5 断言失败可定位（期望值/实际值 + 截图） ============
    try {
        $failScn = Invoke-Json 'Post' '/api/ui/scenarios' $auth (@{
            projectId = $projId; environmentId = $envId; name = '断言失败场景'; description = 'A-5 失败定位'; status = 1
        } | ConvertTo-Json -Compress)
        $failScnId = $failScn.data.id
        $failSteps = @(
            @{ seq = 1; name = '打开登录页'; stepType = 'navigate'; params = @{ url = '/login' } },
            @{ seq = 2; name = '输入用户名'; stepType = 'input'; elementId = $eUser.id; params = @{ value = 'admin' } },
            @{ seq = 3; name = '输入密码'; stepType = 'input'; elementId = $ePwd.id; params = @{ value = '123456' } },
            @{ seq = 4; name = '点击提交'; stepType = 'click'; elementId = $eSubmit.id },
            @{ seq = 5; name = '断言页面标题（故意写错）'; stepType = 'assert'; asserts = @(@{ type = 'page_title'; op = 'contains'; expected = '这是一个不存在的标题' }) },
            @{ seq = 6; name = '失败后不应执行'; stepType = 'assert'; asserts = @(@{ type = 'text_exists'; expected = '欢迎' }) }
        )
        Invoke-Json 'Put' "/api/ui/scenarios/$failScnId/steps" $auth (@{ steps = $failSteps } | ConvertTo-Json -Compress -Depth 8) | Out-Null
        $failRun = Invoke-Json 'Post' "/api/ui/scenarios/$failScnId/run" $auth $null
        $failExecId = $failRun.data.executionId
        $failSummary = Wait-Execution $failExecId $auth
        $failDetailId = Get-DetailId $failExecId $auth
        $failDetail = Invoke-Json 'Get' "/api/executions/$failExecId/details/$failDetailId" $auth $null
        $failStepsResult = Get-StepResults $failExecId $failDetailId $auth
        $badStep = @($failStepsResult | Where-Object { $_.status -ne 1 }) | Select-Object -First 1
        $shotPath = Resolve-ScreenshotPath $badStep.screenshotPath
        $summaryOk = $failSummary.data.failed -eq 1 -and $failSummary.data.passed -eq 0
        $detailOk = $failDetail.data.status -eq 2
        $seqFailOk = $badStep.seq -eq 5
        $msgOk = ($badStep.errorMessage -like '*期望*') -and ($badStep.errorMessage -like '*实际*')
        $stopOk = $failStepsResult.Count -eq 5
        $shotOk = ($badStep.screenshotPath -like '/uploads/ui-screenshot/*') -and (Test-Path $shotPath)
        $okFail = $summaryOk -and $detailOk -and $seqFailOk -and $msgOk -and $stopOk -and $shotOk
        Add-Result 'A-5' 'A-5 断言失败可定位' ($(if ($okFail) { 'PASS' } else { 'FAIL' })) `
            "execId=$failExecId summary=$summaryOk detail=$detailOk seq=$seqFailOk(=$($badStep.seq)) msg=$msgOk stop=$stopOk shot=$shotOk($($badStep.screenshotPath))"
    } catch { Add-Result 'A-5' 'A-5 断言失败可定位' 'FAIL' $_.Exception.Message }

    # ============ A-7 报告复用（执行历史过滤 + 报告统计一致） ============
    try {
        $uiHistory = Invoke-Json 'Get' "/api/executions?projectId=$projId&page=1&size=20&execType=2" $auth $null
        $apiHistory = Invoke-Json 'Get' "/api/executions?projectId=$projId&page=1&size=20&execType=1" $auth $null
        $report = Invoke-Json 'Get' "/api/reports/$failExecId" $auth $null
        $errorGroup = @($report.data.errorGroups) | Select-Object -First 1
        $okReport = $uiHistory.data.total -eq 2 -and $apiHistory.data.total -eq 0 `
            -and $report.data.execution.execType -eq 2 -and $report.data.execution.id -eq $failExecId `
            -and @($report.data.failedTop).Count -eq 1 -and $report.data.failedTop[0].caseName -eq '断言失败场景' `
            -and $errorGroup.cases -contains '断言失败场景'
        Add-Result 'A-7' 'A-7 报告复用' ($(if ($okReport) { 'PASS' } else { 'FAIL' })) `
            "uiHistory=$($uiHistory.data.total) apiHistory=$($apiHistory.data.total) failedTop=$(@($report.data.failedTop).Count) lastError=$($errorGroup.error)"
    } catch { Add-Result 'A-7' 'A-7 报告复用' 'FAIL' $_.Exception.Message }

    # ============ A-11 级联清理（删场景清步骤，执行历史与步骤结果保留） ============
    try {
        $cascadeScn = Invoke-Json 'Post' '/api/ui/scenarios' $auth (@{
            projectId = $projId; environmentId = $envId; name = '待删除场景'; description = 'A-11 级联清理'; status = 1
        } | ConvertTo-Json -Compress)
        $cascadeScnId = $cascadeScn.data.id
        $cascadeSteps = @(
            @{ seq = 1; name = '打开登录页'; stepType = 'navigate'; params = @{ url = '/login' } },
            @{ seq = 2; name = '断言标题'; stepType = 'assert'; asserts = @(@{ type = 'page_title'; op = 'contains'; expected = '登录' }) }
        )
        Invoke-Json 'Put' "/api/ui/scenarios/$cascadeScnId/steps" $auth (@{ steps = $cascadeSteps } | ConvertTo-Json -Compress -Depth 8) | Out-Null
        $cascadeRun = Invoke-Json 'Post' "/api/ui/scenarios/$cascadeScnId/run" $auth $null
        $cascadeExecId = $cascadeRun.data.executionId
        $null = Wait-Execution $cascadeExecId $auth
        $cascadeDetailId = Get-DetailId $cascadeExecId $auth

        Invoke-Json 'Delete' "/api/ui/scenarios/$cascadeScnId" $auth $null | Out-Null
        $gone = Invoke-Json 'Get' "/api/ui/scenarios/$cascadeScnId" $auth $null
        $sqlStep = "SELECT COUNT(*) FROM ui_step WHERE scenario_id=$cascadeScnId"
        $sqlResult = "SELECT COUNT(*) FROM ui_step_result WHERE detail_id=$cascadeDetailId"
        $stepCount = (& mysql -uroot -proot apigentest -N -e $sqlStep 2>$null | Select-Object -First 1).Trim()
        $resultCount = (& mysql -uroot -proot apigentest -N -e $sqlResult 2>$null | Select-Object -First 1).Trim()
        $keptDetail = Invoke-Json 'Get' "/api/executions/$cascadeExecId/details/$cascadeDetailId" $auth $null
        $keptSteps = Get-StepResults $cascadeExecId $cascadeDetailId $auth
        $goneOk = $gone.code -eq 20002
        $stepClearedOk = $stepCount -eq '0'
        $resultKeptOk = $resultCount -eq '2'
        $historyOk = $keptDetail.code -eq 0 -and $keptDetail.data.scenarioId -eq $null `
            -and $keptDetail.data.scenarioName -eq '待删除场景'
        $snapshotOk = $keptSteps.Count -eq 2 -and $keptSteps[1].stepName -eq '断言标题'
        $okCascade = $goneOk -and $stepClearedOk -and $resultKeptOk -and $historyOk -and $snapshotOk
        Add-Result 'A-11' 'A-11 级联清理' ($(if ($okCascade) { 'PASS' } else { 'FAIL' })) `
            "scenarioGone=$goneOk($($gone.code)) uiStep=$stepCount uiStepResult=$resultCount history=$historyOk($($keptDetail.data.scenarioName)) snapshot=$snapshotOk($($keptSteps.Count))"
    } catch { Add-Result 'A-11' 'A-11 级联清理' 'FAIL' $_.Exception.Message }

    # ============ A-12 元素删除保护 ============
    try {
        $guardScn = Invoke-Json 'Post' '/api/ui/scenarios' $auth (@{
            projectId = $projId; environmentId = $envId; name = '元素引用场景'; description = 'A-12 元素删除保护'; status = 1
        } | ConvertTo-Json -Compress)
        $guardScnId = $guardScn.data.id
        $guardEl = Invoke-Json 'Post' '/api/ui/elements' $auth (@{
            projectId = $projId; name = '待删除元素'; locatorType = 'css'; locatorValue = '#username'; status = 1
        } | ConvertTo-Json -Compress)
        $guardElId = $guardEl.data.id
        Invoke-Json 'Put' "/api/ui/scenarios/$guardScnId/steps" $auth (@{ steps = @(
            @{ seq = 1; name = '打开登录页'; stepType = 'navigate'; params = @{ url = '/login' } },
            @{ seq = 2; name = '断言元素存在'; stepType = 'assert'; elementId = $guardElId; asserts = @(@{ type = 'element_exists' }) }
        ) } | ConvertTo-Json -Compress -Depth 8) | Out-Null

        $blocked = Invoke-Json 'Delete' "/api/ui/elements/$guardElId" $auth $null
        $guardRun = Invoke-Json 'Post' "/api/ui/scenarios/$guardScnId/run" $auth $null
        $guardExecId = $guardRun.data.executionId
        $null = Wait-Execution $guardExecId $auth
        $guardDetailId = Get-DetailId $guardExecId $auth

        # 解除引用后可正常删除，历史步骤结果仍可读
        Invoke-Json 'Delete' "/api/ui/scenarios/$guardScnId" $auth $null | Out-Null
        $deleted = Invoke-Json 'Delete' "/api/ui/elements/$guardElId" $auth $null
        $historySteps = Get-StepResults $guardExecId $guardDetailId $auth
        $okGuard = $blocked.code -eq 40001 -and $deleted.code -eq 0 -and $blocked.message -like '*引用*' `
            -and $historySteps.Count -eq 2 -and $historySteps[1].stepName -eq '断言元素存在'
        Add-Result 'A-12' 'A-12 元素删除保护' ($(if ($okGuard) { 'PASS' } else { 'FAIL' })) `
            "blockedCode=$($blocked.code) msg=$($blocked.message) afterUnref=$($deleted.code) historySteps=$($historySteps.Count)"
    } catch { Add-Result 'A-12' 'A-12 元素删除保护' 'FAIL' $_.Exception.Message }

    # ============ A-6 接口前置 + 变量注入 ============
    try {
        $preCase = Invoke-Json 'Post' '/api/cases' $auth (@{
            projectId = $projId; name = 'mock 取 token'; scenarioType = 'normal'; method = 'GET'
            urlTemplate = '/api/token?user=admin'
            asserts = '[{"type":"statusCode","expect":200}]'
            extractVars = '[{"from":"response","expr":"$.data.token","varName":"token"}]'
            status = 1
        } | ConvertTo-Json -Compress)
        $preScn = Invoke-Json 'Post' '/api/ui/scenarios' $auth (@{
            projectId = $projId; environmentId = $envId; name = '前置接口变量场景'
            description = 'A-6 接口前置'; preCaseIds = @($preCase.data.id); status = 1
        } | ConvertTo-Json -Compress)
        $preScnId = $preScn.data.id
        Invoke-Json 'Put' "/api/ui/scenarios/$preScnId/steps" $auth (@{ steps = @(
            @{ seq = 1; name = '打开带 token 的列表页'; stepType = 'navigate'; params = @{ url = '/list?user={{token}}' } },
            @{ seq = 2; name = '断言变量已注入'; stepType = 'assert'; elementId = $eWelcome.id; asserts = @(@{ type = 'element_text'; op = 'contains'; expected = 'mock-token-123' }) }
        ) } | ConvertTo-Json -Compress -Depth 8) | Out-Null
        $preRun = Invoke-Json 'Post' "/api/ui/scenarios/$preScnId/run" $auth $null
        $preSummary = Wait-Execution $preRun.data.executionId $auth
        $preDetailId = Get-DetailId $preRun.data.executionId $auth
        $preSteps = Get-StepResults $preRun.data.executionId $preDetailId $auth
        $okPre = $preSummary.data.passed -eq 1 -and $preSummary.data.failed -eq 0 -and @($preSteps | Where-Object { $_.status -ne 1 }).Count -eq 0
        Add-Result 'A-6' 'A-6 接口前置生效' ($(if ($okPre) { 'PASS' } else { 'FAIL' })) `
            "caseId=$($preCase.data.id) passed=$($preSummary.data.passed) url=$($preSteps[0].pageUrl)"
    } catch { Add-Result 'A-6' 'A-6 接口前置生效' 'FAIL' $_.Exception.Message }

    # ============ A-8 权限控制（只读成员） ============
    try {
        $roUser = "uiro$ts"
        $null = Invoke-Json 'Post' '/api/auth/register' @{} (@{ username = $roUser; password = '123456'; nickname = $roUser } | ConvertTo-Json -Compress)
        $roLogin = Invoke-Json 'Post' '/api/auth/login' @{} (@{ username = $roUser; password = '123456' } | ConvertTo-Json -Compress)
        $roAuth = @{ Authorization = "Bearer $($roLogin.data.token)" }
        $invite = Invoke-Json 'Post' "/api/projects/$projId/members" $auth (@{ username = $roUser; role = 2 } | ConvertTo-Json -Compress)
        $readOk = Invoke-Json 'Get' "/api/projects/$projId/ui/scenarios?page=1&size=5" $roAuth $null
        $roCreate = Invoke-Json 'Post' '/api/ui/elements' $roAuth (@{
            projectId = $projId; name = '只读成员元素'; locatorType = 'css'; locatorValue = '#x'; status = 1
        } | ConvertTo-Json -Compress)
        $roSave = Invoke-Json 'Put' "/api/ui/scenarios/$scnId/steps" $roAuth (@{ steps = @() } | ConvertTo-Json -Compress -Depth 5)
        $roRun = Invoke-Json 'Post' "/api/ui/scenarios/$scnId/run" $roAuth $null
        $okPerm = $invite.code -eq 0 -and $readOk.code -eq 0 `
            -and $roCreate.code -eq 30002 -and $roSave.code -eq 30002 -and $roRun.code -eq 30002
        Add-Result 'A-8' 'A-8 权限控制' ($(if ($okPerm) { 'PASS' } else { 'FAIL' })) `
            "read=$($readOk.code) create=$($roCreate.code) saveSteps=$($roSave.code) run=$($roRun.code)"
    } catch { Add-Result 'A-8' 'A-8 权限控制' 'FAIL' $_.Exception.Message }

    # ============ A-9 定时任务（UI 执行类型） ============
    try {
        $taskAll = Invoke-Json 'Post' "/api/projects/$projId/tasks" $auth (@{
            name = "ui-task-all-$ts"; cron = '0 0 2 * * ?'; execType = 2; scope = @{ type = 'all' }; enabled = 1
        } | ConvertTo-Json -Compress -Depth 5)
        [void]$taskIds.Add($taskAll.data.id)
        $taskIdsScn = Invoke-Json 'Post' "/api/projects/$projId/tasks" $auth (@{
            name = "ui-task-scn-$ts"; cron = '0 0 3 * * ?'; execType = 2
            scope = @{ type = 'scenarioIds'; scenarioIds = @($scnId) }; enabled = 1
        } | ConvertTo-Json -Compress -Depth 5)
        [void]$taskIds.Add($taskIdsScn.data.id)
        $badScope = Invoke-Json 'Post' "/api/projects/$projId/tasks" $auth (@{
            name = "ui-task-bad-$ts"; cron = '0 0 4 * * ?'; execType = 2
            scope = @{ type = 'caseIds'; caseIds = @(1) }; enabled = 1
        } | ConvertTo-Json -Compress -Depth 5)

        $taskRun = Invoke-Json 'Post' "/api/tasks/$($taskAll.data.id)/run" $auth $null
        $taskSummary = Wait-Execution $taskRun.data.executionId $auth
        $okTask = $taskAll.code -eq 0 -and $taskAll.data.execType -eq 2 -and $taskAll.data.environmentId -eq $null `
            -and $taskIdsScn.code -eq 0 -and $badScope.code -eq 20001 `
            -and $taskSummary.data.execType -eq 2 -and $taskSummary.data.triggerType -eq 2 -and $taskSummary.data.totalCases -ge 2
        Add-Result 'A-9' 'A-9 定时任务' ($(if ($okTask) { 'PASS' } else { 'FAIL' })) `
            "execType=$($taskAll.data.execType) env=$($taskAll.data.environmentId) badScope=$($badScope.code) execId=$($taskRun.data.executionId) total=$($taskSummary.data.totalCases) trigger=$($taskSummary.data.triggerType)"
    } catch { Add-Result 'A-9' 'A-9 定时任务' 'FAIL' $_.Exception.Message }

    # ============ A-10 CI 触发（execType=2） ============
    try {
        $ciToken = (Invoke-Json 'Post' '/api/admin/ci/token/regenerate' $auth $null).data.token
        $ciHeaders = @{ 'X-CI-Token' = $ciToken }
        $ciRun = Invoke-Json 'Post' '/api/ci/run' $ciHeaders (@{
            projectId = $projId; execType = 2; scope = @{ type = 'scenarioIds'; scenarioIds = @($scnId) }
        } | ConvertTo-Json -Compress -Depth 5)
        $ciSummary = Wait-Execution $ciRun.data.executionId $auth
        $ciBad = Invoke-Json 'Post' '/api/ci/run' @{ 'X-CI-Token' = 'invalid-token' } (@{
            projectId = $projId; execType = 2; scope = @{ type = 'all' }
        } | ConvertTo-Json -Compress -Depth 5)
        $okCi = $ciRun.code -eq 0 -and $ciSummary.data.execType -eq 2 -and $ciSummary.data.triggerType -eq 3 `
            -and $ciSummary.data.totalCases -eq 1 -and $ciBad.code -eq 30002
        Add-Result 'A-10' 'A-10 CI 触发' ($(if ($okCi) { 'PASS' } else { 'FAIL' })) `
            "execId=$($ciRun.data.executionId) execType=$($ciSummary.data.execType) trigger=$($ciSummary.data.triggerType) total=$($ciSummary.data.totalCases) badToken=$($ciBad.code)"
    } catch { Add-Result 'A-10' 'A-10 CI 触发' 'FAIL' $_.Exception.Message }

    # ============ 清理 ============
    foreach ($tid in $taskIds) {
        try { Invoke-Json 'Delete' "/api/tasks/$tid" $auth $null | Out-Null } catch { }
    }
    if ($secondProjId) {
        try { Invoke-Json 'Delete' "/api/projects/$secondProjId" $auth $null | Out-Null } catch { }
    }
    try {
        $del = Invoke-Json 'Delete' "/api/projects/$projId" $auth $null
        $counts = (& mysql -uroot -proot apigentest -N -e "SELECT (SELECT COUNT(*) FROM ui_element WHERE project_id=$projId), (SELECT COUNT(*) FROM ui_scenario WHERE project_id=$projId), (SELECT COUNT(*) FROM execution WHERE project_id=$projId)" 2>$null | Select-Object -First 1).Trim()
        $okClean = $del.code -eq 0 -and $counts -match '^0\s+0\s+0$'
        Add-Result 'ui_cleanup' '清理回归项目' ($(if ($okClean) { 'PASS' } else { 'FAIL' })) "deleted=$($del.code) left=[$counts]"
    } catch { Add-Result 'ui_cleanup' '清理回归项目' 'FAIL' $_.Exception.Message }
}

# ============ 汇总 ============
$passN = @($results | Where-Object { $_.status -eq 'PASS' }).Count
$failN = @($results | Where-Object { $_.status -eq 'FAIL' }).Count
Write-Host ''
Write-Host '========== UI REGRESSION SUMMARY =========='
Write-Host "TOTAL=$($results.Count) PASS=$passN FAIL=$failN"
$out = [pscustomobject]@{ time = Get-Date -Format 'yyyy-MM-dd HH:mm:ss'; base = $base; mock = $mockBase; total = $results.Count; pass = $passN; fail = $failN; items = $results }
$out | ConvertTo-Json -Depth 6 | Set-Content -Path $OutFile -Encoding UTF8
Write-Host "result saved: $OutFile"
if ($failN -gt 0) { exit 1 } else { exit 0 }
