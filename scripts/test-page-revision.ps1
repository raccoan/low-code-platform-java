param(
    [string]$BaseUrl = 'http://localhost:8080',
    [PSCredential]$Credential
)

$ErrorActionPreference = 'Stop'
$base = $BaseUrl.TrimEnd('/')
$jsonType = 'application/json'
$name = 'revision-test-' + [guid]::NewGuid().ToString('N')

# 使用独立的 HTTP 会话保存登录 Cookie，模拟同一用户的两个编辑标签页。
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
if ($null -eq $Credential) {
    $Credential = Get-Credential -Message 'Enter an existing low-code account.'
}
if ($null -eq $Credential) {
    throw 'Login credentials are required.'
}

# 从同一个会话获取当前 CSRF Token，并按后端返回的请求头名称构造 Header。
function Get-CsrfHeaders {
    param(
        [string]$ApiBase,
        [Microsoft.PowerShell.Commands.WebRequestSession]$WebSession
    )

    $csrf = Invoke-RestMethod -Method Get -Uri "$ApiBase/api/auth/csrf" -WebSession $WebSession
    if ([string]::IsNullOrWhiteSpace($csrf.headerName) -or [string]::IsNullOrWhiteSpace($csrf.token)) {
        throw 'The server did not return a valid CSRF token.'
    }
    $headers = @{}
    $headers[$csrf.headerName] = $csrf.token
    return $headers
}

# 登录接口接收表单，Spring Security 验证密码后将身份保存到 Session。
$loginBody = @{
    username = $Credential.UserName
    password = $Credential.GetNetworkCredential().Password
}
Invoke-RestMethod -Method Post -Uri "$base/api/auth/login" -WebSession $session `
    -Headers (Get-CsrfHeaders -ApiBase $base -WebSession $session) `
    -ContentType 'application/x-www-form-urlencoded' -Body $loginBody | Out-Null
$loginBody = $null

try {
    # 向后端确认当前用户，避免在未建立登录身份时继续测试。
    $identity = Invoke-RestMethod -Method Get -Uri "$base/api/auth/me" -WebSession $session
    if (-not $identity.success -or $identity.data.username -ne $Credential.UserName) {
        throw 'Login session did not establish the expected user.'
    }
    Write-Host "Authenticated as $($identity.data.username)."

    # 登录后旧 Token 会被刷新；创建、保存等写操作均重新获取 Token。
    $createBody = @{ name = $name; description = ''; schema = @() } |
        ConvertTo-Json -Depth 10 -Compress
    $created = (Invoke-RestMethod -Method Post -Uri "$base/api/pages" -WebSession $session `
        -Headers (Get-CsrfHeaders -ApiBase $base -WebSession $session) `
        -ContentType $jsonType -Body $createBody).data
    $pageUrl = "$base/api/pages/$($created.id)"
    $oldVersion = $created.version
    Write-Host "Test page: $name ($($created.id))"

    # 标签页 A 使用原始版本保存，后端应生成下一版本。
    $firstBody = @{
        expectedVersion = $oldVersion
        schema = @(@{ id = 'text-1'; type = 'text'; props = @{ text = 'Saved by tab A' } })
    } | ConvertTo-Json -Depth 10 -Compress

    $saved = (Invoke-RestMethod -Method Put -Uri $pageUrl -WebSession $session `
        -Headers (Get-CsrfHeaders -ApiBase $base -WebSession $session) `
        -ContentType $jsonType -Body $firstBody).data
    if ($saved.version -ne ($oldVersion + 1)) {
        throw 'The successful save did not advance the version by one.'
    }

    # 标签页 B 使用同一登录身份和旧版本提交，验证后端拒绝覆盖。
    $staleBody = @{ expectedVersion = $oldVersion; schema = @() } |
        ConvertTo-Json -Depth 10 -Compress
    $staleHeaders = Get-CsrfHeaders -ApiBase $base -WebSession $session

    try {
        Invoke-RestMethod -Method Put -Uri $pageUrl -WebSession $session `
            -Headers $staleHeaders `
            -ContentType $jsonType -Body $staleBody | Out-Null
        throw 'The stale save succeeded. Expected HTTP 409.'
    } catch {
        if ($null -eq $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 409) {
            throw
        }
        Write-Host 'Stale save returned HTTP 409.'
    }

    # GET 请求携带 Session，读取当前画布及历史版本确认没有被旧请求覆盖。
    $current = (Invoke-RestMethod -Method Get -Uri $pageUrl -WebSession $session).data
    $history = (Invoke-RestMethod -Method Get -Uri "$base/api/versions/page/$($created.id)" -WebSession $session).data
    $versions = ($history | ForEach-Object { $_.version } | Sort-Object) -join ','

    if ($current.version -ne $saved.version -or $current.schema[0].props.text -ne 'Saved by tab A') {
        throw 'The stale save changed the current page.'
    }

    if ($versions -ne "$oldVersion,$($saved.version)") {
        throw "Unexpected version history: $versions"
    }

    Write-Host "PASS: current version $($current.version), history $versions."
} finally {
    # 结束脚本自己的登录会话；测试页仍保留供历史和审计验收。
    try {
        Invoke-RestMethod -Method Post -Uri "$base/api/auth/logout" -WebSession $session `
            -Headers (Get-CsrfHeaders -ApiBase $base -WebSession $session) | Out-Null
    } catch {
        Write-Warning 'The test session could not be logged out.'
    }
}
