$ErrorActionPreference = 'Stop'
$base = 'http://localhost:8080'
$jsonType = 'application/json'
$name = 'revision-test-' + [guid]::NewGuid().ToString('N')

# Create a test page and remember the version seen in both tabs.
$createBody = @{ name = $name; description = ''; schema = @() } |
    ConvertTo-Json -Depth 10 -Compress
$created = (Invoke-RestMethod -Method Post -Uri "$base/api/pages" -ContentType $jsonType -Body $createBody).data
$pageUrl = "$base/api/pages/$($created.id)"
$oldVersion = $created.version
Write-Host "Test page: $name ($($created.id))"

# Tab A saves successfully and advances the version.
$firstBody = @{
    expectedVersion = $oldVersion
    schema = @(@{ id = 'text-1'; type = 'text'; props = @{ text = 'Saved by tab A' } })
} | ConvertTo-Json -Depth 10 -Compress

$saved = (Invoke-RestMethod -Method Put -Uri $pageUrl -ContentType $jsonType -Body $firstBody).data
if ($saved.version -ne ($oldVersion + 1)) {
    throw 'The successful save did not advance the version by one.'
}

# Tab B sends a valid but different canvas with the old version.
$staleBody = @{ expectedVersion = $oldVersion; schema = @() } |
    ConvertTo-Json -Depth 10 -Compress

try {
    Invoke-RestMethod -Method Put -Uri $pageUrl -ContentType $jsonType -Body $staleBody | Out-Null
    throw 'The stale save succeeded. Expected HTTP 409.'
} catch {
    if ($null -eq $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne 409) {
        throw
    }
    Write-Host 'Stale save returned HTTP 409.'
}

# Read the current canvas and its version history back from the server.
$current = (Invoke-RestMethod -Method Get -Uri $pageUrl).data
$history = (Invoke-RestMethod -Method Get -Uri "$base/api/versions/page/$($created.id)").data
$versions = ($history | ForEach-Object { $_.version } | Sort-Object) -join ','

if ($current.version -ne $saved.version -or $current.schema[0].props.text -ne 'Saved by tab A') {
    throw 'The stale save changed the current page.'
}

if ($versions -ne "$oldVersion,$($saved.version)") {
    throw "Unexpected version history: $versions"
}

Write-Host "PASS: current version $($current.version), history $versions."