param(
    [string]$ApiBase = 'http://localhost:8099',
    [string]$VideoDirectory = 'D:\lhr\Desktop\ai\uploads',
    [string]$AdminAccount = 'admin',
    [string]$AdminPassword = 'admin',
    [long]$LinearRegressionFileResourceId = 0
)

$ErrorActionPreference = 'Stop'

function Get-Value {
    param(
        [Parameter(Mandatory = $true)]$InputObject,
        [Parameter(Mandatory = $true)][string[]]$Names
    )
    foreach ($name in $Names) {
        $property = $InputObject.PSObject.Properties[$name]
        if ($null -ne $property) {
            return $property.Value
        }
    }
    return $null
}

function Invoke-PlatformApi {
    param(
        [Parameter(Mandatory = $true)][ValidateSet('GET', 'POST', 'PUT', 'DELETE')][string]$Method,
        [Parameter(Mandatory = $true)][string]$Path,
        $Body
    )
    $parameters = @{
        Method = $Method
        Uri = "$ApiBase$Path"
        Headers = $script:AuthHeaders
    }
    if ($null -ne $Body) {
        $parameters.ContentType = 'application/json; charset=utf-8'
        $parameters.Body = $Body | ConvertTo-Json -Depth 20
    }
    $response = Invoke-RestMethod @parameters
    if ($response.code -ne 0) {
        throw "API request failed: $Method $Path - $($response.message)"
    }
    return $response.data
}

function Send-VideoFile {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Token
    )
    Add-Type -AssemblyName System.Net.Http
    $client = [System.Net.Http.HttpClient]::new()
    $stream = $null
    $multipart = $null
    try {
        $client.DefaultRequestHeaders.Authorization = [System.Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer', $Token)
        $multipart = [System.Net.Http.MultipartFormDataContent]::new()
        $stream = [System.IO.File]::OpenRead($Path)
        $fileContent = [System.Net.Http.StreamContent]::new($stream)
        $fileContent.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::new('video/mp4')
        $disposition = [System.Net.Http.Headers.ContentDispositionHeaderValue]::new('form-data')
        $disposition.Name = '"file"'
        $disposition.FileName = '"video.mp4"'
        $disposition.FileNameStar = [System.IO.Path]::GetFileName($Path)
        $fileContent.Headers.ContentDisposition = $disposition
        $multipart.Add($fileContent)
        $multipart.Add([System.Net.Http.StringContent]::new('VIDEO'), 'fileType')

        $response = $client.PostAsync("$ApiBase/api/files/upload", $multipart).GetAwaiter().GetResult()
        $payload = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
        if (-not $response.IsSuccessStatusCode) {
            throw "Video upload failed: $($response.StatusCode) $payload"
        }
        $result = $payload | ConvertFrom-Json
        if ($result.code -ne 0) {
            throw "Video upload failed: $($result.message)"
        }
        return $result.data
    }
    finally {
        if ($null -ne $multipart) { $multipart.Dispose() }
        if ($null -ne $stream) { $stream.Dispose() }
        $client.Dispose()
    }
}

function Rename-VideoSource {
    param(
        [Parameter(Mandatory = $true)][string]$LegacyName,
        [Parameter(Mandatory = $true)][string]$CanonicalName
    )
    $legacyPath = Join-Path $VideoDirectory $LegacyName
    $canonicalPath = Join-Path $VideoDirectory $CanonicalName
    if (Test-Path -LiteralPath $canonicalPath) {
        if ((Test-Path -LiteralPath $legacyPath) -and
            ((Get-FileHash -LiteralPath $legacyPath -Algorithm SHA256).Hash -ne (Get-FileHash -LiteralPath $canonicalPath -Algorithm SHA256).Hash)) {
            throw "Both source names exist with different contents: $LegacyName / $CanonicalName"
        }
        return $canonicalPath
    }
    if (-not (Test-Path -LiteralPath $legacyPath)) {
        throw "Missing video source: $legacyPath"
    }
    Move-Item -LiteralPath $legacyPath -Destination $canonicalPath
    return $canonicalPath
}

$courseSpecs = @(
    [pscustomobject]@{
        CourseCode = 'ML-LR'
        Title = '线性回归'
        Category = '机器学习'
        LegacyVideo = '111.mp4'
        VideoFile = '机器学习-线性回归-视频演示.mp4'
        VideoTitle = '线性回归视频演示'
        TotalExperience = 335
        ExistingFileResourceId = $LinearRegressionFileResourceId
    },
    [pscustomobject]@{
        CourseCode = 'NN-BASIC'
        Title = '神经网络初探'
        Category = '深度学习'
        LegacyVideo = '211.mp4'
        VideoFile = '深度学习-神经网络初探-视频演示.mp4'
        VideoTitle = '神经网络初探视频演示'
        TotalExperience = 130
        ExistingFileResourceId = 0
    },
    [pscustomobject]@{
        CourseCode = 'DL-CNN'
        Title = '卷积神经网络'
        Category = '深度学习'
        LegacyVideo = '311.mp4'
        VideoFile = '深度学习-卷积神经网络-视频演示.mp4'
        VideoTitle = '卷积神经网络视频演示'
        TotalExperience = 150
        ExistingFileResourceId = 0
    },
    [pscustomobject]@{
        CourseCode = 'NLP-RNN-EMBED'
        Title = '自然语言处理'
        Category = '自然语言处理'
        LegacyVideo = '411.mp4'
        VideoFile = '自然语言处理-视频演示.mp4'
        VideoTitle = '自然语言处理视频演示'
        TotalExperience = 85
        ExistingFileResourceId = 0
    }
)

$chapterSpecs = @(
    [pscustomobject]@{ Key = 'VIDEO'; Suffix = 'VIDEO'; Title = '视频演示'; Description = '通过课程视频建立本课程的核心概念与学习目标。'; SortOrder = 1 },
    [pscustomobject]@{ Key = 'CODE_GAME'; Suffix = 'CODE-GAME'; Title = '代码游戏'; Description = '通过课程配套互动游戏巩固核心概念与操作过程。'; SortOrder = 2 },
    [pscustomobject]@{ Key = 'QUESTIONS'; Suffix = 'QUESTIONS'; Title = '关联题目'; Description = '通过课程关联题目检查知识点掌握情况。'; SortOrder = 3 },
    [pscustomobject]@{ Key = 'CODE_RUN'; Suffix = 'CODE-RUN'; Title = '代码运行'; Description = '查看配套代码并进入实验环境完成运行实践。'; SortOrder = 4 }
)

$resourceChapterKey = @{
    VIDEO = 'VIDEO'
    CODE = 'CODE_RUN'
    QUESTION = 'QUESTIONS'
    GAME = 'CODE_GAME'
    LAB = 'CODE_RUN'
}

foreach ($spec in $courseSpecs) {
    $spec | Add-Member -NotePropertyName VideoPath -NotePropertyValue (Rename-VideoSource -LegacyName $spec.LegacyVideo -CanonicalName $spec.VideoFile)
}

$loginResponse = Invoke-RestMethod -Method Post -Uri "$ApiBase/api/auth/login" -ContentType 'application/json; charset=utf-8' -Body (@{
    account = $AdminAccount
    password = $AdminPassword
} | ConvertTo-Json)
if ($loginResponse.code -ne 0) {
    throw "Admin login failed: $($loginResponse.message)"
}
$accessToken = $loginResponse.data.accessToken
$script:AuthHeaders = @{ Authorization = "Bearer $accessToken" }

$categories = @(Invoke-PlatformApi -Method GET -Path '/api/admin/categories')
$courses = @(Invoke-PlatformApi -Method GET -Path '/api/admin/courses')
$chapters = @(Invoke-PlatformApi -Method GET -Path '/api/admin/chapters')
$resources = @(Invoke-PlatformApi -Method GET -Path '/api/admin/resources')

$backupDirectory = Join-Path (Resolve-Path (Join-Path $PSScriptRoot '..\backups')).Path ("course-video-setup-" + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $backupDirectory -Force | Out-Null
[pscustomobject]@{
    createdAt = (Get-Date).ToString('o')
    categories = $categories
    courses = $courses
    chapters = $chapters
    resources = $resources
} | ConvertTo-Json -Depth 30 | Set-Content -LiteralPath (Join-Path $backupDirectory 'before.json') -Encoding UTF8

$configured = @()
foreach ($spec in $courseSpecs) {
    $course = $courses | Where-Object { (Get-Value $_ @('courseCode', 'course_code')) -eq $spec.CourseCode } | Select-Object -First 1
    if ($null -eq $course) {
        throw "Course not found: $($spec.CourseCode)"
    }
    $category = $categories | Where-Object { (Get-Value $_ @('name', 'NAME')) -eq $spec.Category } | Select-Object -First 1
    if ($null -eq $category) {
        throw "Category not found: $($spec.Category)"
    }
    $courseId = [long](Get-Value $course @('id', 'ID'))
    $categoryId = [long](Get-Value $category @('id', 'ID'))
    Invoke-PlatformApi -Method PUT -Path "/api/admin/courses/$courseId" -Body @{
        categoryId = $categoryId
        title = $spec.Title
        totalExperience = $spec.TotalExperience
    } | Out-Null

    $courseChapters = @($chapters | Where-Object { [long](Get-Value $_ @('course_id', 'courseId', 'COURSE_ID')) -eq $courseId } | Sort-Object @{ Expression = { [int](Get-Value $_ @('sort_order', 'sortOrder', 'SORT_ORDER')) } }, @{ Expression = { [long](Get-Value $_ @('id', 'ID')) } })
    $selectedIds = @{}
    $chapterIds = @{}
    foreach ($chapterSpec in $chapterSpecs) {
        $targetCode = "$($spec.CourseCode)-$($chapterSpec.Suffix)"
        $chapter = $courseChapters | Where-Object {
            (Get-Value $_ @('chapter_code', 'chapterCode', 'CHAPTER_CODE')) -eq $targetCode
        } | Select-Object -First 1
        if ($null -eq $chapter) {
            $chapter = $courseChapters | Where-Object {
                -not $selectedIds.ContainsKey([string](Get-Value $_ @('id', 'ID')))
            } | Select-Object -First 1
        }
        if ($null -eq $chapter) {
            $chapter = Invoke-PlatformApi -Method POST -Path '/api/admin/chapters' -Body @{
                chapterCode = $targetCode
                courseId = $courseId
                title = $chapterSpec.Title
                description = $chapterSpec.Description
                sortOrder = $chapterSpec.SortOrder
            }
        }
        else {
            $chapterId = [long](Get-Value $chapter @('id', 'ID'))
            $chapter = Invoke-PlatformApi -Method PUT -Path "/api/admin/chapters/$chapterId" -Body @{
                chapterCode = $targetCode
                courseId = $courseId
                title = $chapterSpec.Title
                description = $chapterSpec.Description
                sortOrder = $chapterSpec.SortOrder
            }
        }
        $chapterId = [long](Get-Value $chapter @('id', 'ID'))
        $selectedIds[[string]$chapterId] = $true
        $chapterIds[$chapterSpec.Key] = $chapterId
    }

    $originalChapterIds = @($courseChapters | ForEach-Object { [long](Get-Value $_ @('id', 'ID')) })
    $courseResources = @($resources | Where-Object { $originalChapterIds -contains [long](Get-Value $_ @('chapter_id', 'chapterId', 'CHAPTER_ID')) })
    foreach ($resource in $courseResources) {
        $resourceId = [long](Get-Value $resource @('id', 'ID'))
        $type = [string](Get-Value $resource @('type', 'TYPE'))
        $targetKey = $resourceChapterKey[$type]
        if ([string]::IsNullOrWhiteSpace($targetKey)) {
            throw "Unsupported resource type $type for resource $resourceId"
        }
        $body = @{
            chapterId = $chapterIds[$targetKey]
            type = $type
            title = Get-Value $resource @('title', 'TITLE')
            fileName = Get-Value $resource @('file_name', 'fileName', 'FILE_NAME')
            fileResourceId = Get-Value $resource @('file_resource_id', 'fileResourceId', 'FILE_RESOURCE_ID')
            difficulty = Get-Value $resource @('difficulty', 'DIFFICULTY')
            experience = Get-Value $resource @('experience', 'EXPERIENCE')
            sortOrder = Get-Value $resource @('sort_order', 'sortOrder', 'SORT_ORDER')
        }
        if ($type -eq 'QUESTION') {
            $body.questionStem = Get-Value $resource @('QUESTION_STEM', 'questionStem', 'question_stem')
            $body.optionA = Get-Value $resource @('OPTION_A', 'optionA', 'option_a')
            $body.optionB = Get-Value $resource @('OPTION_B', 'optionB', 'option_b')
            $body.optionC = Get-Value $resource @('OPTION_C', 'optionC', 'option_c')
            $body.optionD = Get-Value $resource @('OPTION_D', 'optionD', 'option_d')
            $body.correctAnswer = Get-Value $resource @('CORRECT_ANSWER', 'correctAnswer', 'correct_answer')
            $body.explanation = Get-Value $resource @('EXPLANATION', 'explanation')
        }
        Invoke-PlatformApi -Method PUT -Path "/api/admin/resources/$resourceId" -Body $body | Out-Null
    }

    $extraChapters = @($courseChapters | Where-Object { -not $selectedIds.ContainsKey([string](Get-Value $_ @('id', 'ID'))) })
    foreach ($extra in $extraChapters) {
        $extraId = [long](Get-Value $extra @('id', 'ID'))
        Invoke-PlatformApi -Method DELETE -Path "/api/admin/chapters/$extraId" | Out-Null
    }

    $currentResources = @(Invoke-PlatformApi -Method GET -Path "/api/admin/resources?chapterId=$($chapterIds['VIDEO'])")
    $videoResource = $currentResources | Where-Object { (Get-Value $_ @('type', 'TYPE')) -eq 'VIDEO' } | Select-Object -First 1
    $fileResourceId = if ($null -ne $videoResource) { [long](Get-Value $videoResource @('file_resource_id', 'fileResourceId', 'FILE_RESOURCE_ID')) } else { 0 }
    if ($fileResourceId -le 0 -and $spec.ExistingFileResourceId -gt 0) {
        $existingFile = Invoke-PlatformApi -Method GET -Path "/api/files/$($spec.ExistingFileResourceId)/info"
        if ([long](Get-Value $existingFile @('sizeBytes', 'size_bytes', 'SIZE_BYTES')) -ne (Get-Item -LiteralPath $spec.VideoPath).Length) {
            throw "Existing file resource $($spec.ExistingFileResourceId) does not match $($spec.VideoFile)"
        }
        $fileResourceId = $spec.ExistingFileResourceId
    }
    if ($fileResourceId -le 0) {
        $uploaded = Send-VideoFile -Path $spec.VideoPath -Token $accessToken
        $fileResourceId = [long](Get-Value $uploaded @('id', 'ID'))
    }

    $videoBody = @{
        chapterId = $chapterIds['VIDEO']
        type = 'VIDEO'
        title = $spec.VideoTitle
        fileName = $spec.VideoFile
        fileResourceId = $fileResourceId
        difficulty = Get-Value $course @('difficulty', 'DIFFICULTY')
        sortOrder = 1
    }
    if ($null -eq $videoResource) {
        $videoResource = Invoke-PlatformApi -Method POST -Path '/api/admin/resources' -Body $videoBody
    }
    else {
        $videoBody.experience = Get-Value $videoResource @('experience', 'EXPERIENCE')
        $videoId = [long](Get-Value $videoResource @('id', 'ID'))
        $videoResource = Invoke-PlatformApi -Method PUT -Path "/api/admin/resources/$videoId" -Body $videoBody
    }

    $configured += [pscustomobject]@{
        courseId = $courseId
        courseCode = $spec.CourseCode
        title = $spec.Title
        category = $spec.Category
        videoFile = $spec.VideoFile
        videoResourceId = [long](Get-Value $videoResource @('id', 'ID'))
        fileResourceId = $fileResourceId
        chapters = $chapterIds
    }
}

$unusedCategory = $categories | Where-Object { (Get-Value $_ @('name', 'NAME')) -eq '神经网络' } | Select-Object -First 1
if ($null -ne $unusedCategory) {
    $latestCourses = @(Invoke-PlatformApi -Method GET -Path '/api/admin/courses')
    $unusedCategoryId = [long](Get-Value $unusedCategory @('id', 'ID'))
    $stillUsed = $latestCourses | Where-Object { [long](Get-Value $_ @('categoryId', 'category_id', 'CATEGORY_ID')) -eq $unusedCategoryId }
    if ($null -eq $stillUsed) {
        Invoke-PlatformApi -Method DELETE -Path "/api/admin/categories/$unusedCategoryId" | Out-Null
    }
}

$finalCourses = @(Invoke-PlatformApi -Method GET -Path '/api/admin/courses')
foreach ($spec in $courseSpecs) {
    $course = $finalCourses | Where-Object { (Get-Value $_ @('courseCode', 'course_code')) -eq $spec.CourseCode } | Select-Object -First 1
    $finalChapters = @($course.chapters)
    if ($finalChapters.Count -ne 4) {
        throw "Course $($spec.CourseCode) has $($finalChapters.Count) chapters after setup; expected 4"
    }
    $video = @($finalChapters | ForEach-Object { $_.resources } | Where-Object { $_.type -eq 'VIDEO' })
    if ($video.Count -ne 1 -or $null -eq $video[0].fileResourceId) {
        throw "Course $($spec.CourseCode) does not have exactly one bound video"
    }
}

[pscustomobject]@{
    backupDirectory = $backupDirectory
    configuredCourses = $configured
} | ConvertTo-Json -Depth 12
