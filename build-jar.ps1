# בונה MedicalSim3D.jar ריץ-הכל מתוך src/ - מריצים מתיקיית הפרויקט:
#   .\build-jar.ps1
# לאחר מכן מריצים עם:
#   java -jar MedicalSim3D.jar
# (חייבים להריץ מתיקיית הפרויקט - כדי ש-lib/ ו-Models/ יימצאו לצידו)

$ErrorActionPreference = "Stop"

$libJars = Get-ChildItem lib\*.jar | ForEach-Object { "lib/$($_.Name)" }
$classPath = ($libJars -join ";")

if (Test-Path bin_release) { Remove-Item -Recurse -Force bin_release }
New-Item -ItemType Directory -Path bin_release | Out-Null

$sources = Get-ChildItem -Recurse -Path src -Filter *.java | ForEach-Object { $_.FullName }
& javac -encoding UTF-8 -d bin_release -cp $classPath $sources
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

# עטיפת שורת ה-Class-Path לפי מגבלת 72 התווים לשורה של פורמט ה-manifest
# (שורת המשך מתחילה ברווח בודד)
$fullLine = "Class-Path: " + ($libJars -join " ")
$wrapped = New-Object System.Collections.Generic.List[string]
while ($fullLine.Length -gt 70) {
    $cut = $fullLine.Substring(0, 70).LastIndexOf(" ")
    if ($cut -lt 1) { $cut = 70 }
    # לא לחתוך את הרווח עצמו - הוא צריך להישמר כתוכן אמיתי אחרי שהמעטפת מסירה
    # את הרווח המחייב היחיד שפותח כל שורת המשך (אחרת שני שמות קבצים מתאחדים)
    $wrapped.Add($fullLine.Substring(0, $cut))
    $fullLine = " " + $fullLine.Substring($cut)
}
$wrapped.Add($fullLine)

# קובץ זמני מחוץ לפרויקט: כתיבה חוזרת ל-manifest.txt בתיקייה נכשלה לפעמים ב-Access denied
$manifestPath = [IO.Path]::GetTempFileName()
$manifestLines = @("Manifest-Version: 1.0", "Main-Class: game.MedicalSim3D") + $wrapped + @("", "")
$manifestLines -join "`r`n" | Out-File -FilePath $manifestPath -Encoding ascii -NoNewline

if (Test-Path MedicalSim3D.jar) { Remove-Item MedicalSim3D.jar }
& jar cfm MedicalSim3D.jar $manifestPath -C bin_release .
if ($LASTEXITCODE -ne 0) { throw "jar packaging failed" }
Remove-Item $manifestPath -ErrorAction SilentlyContinue

Remove-Item -Recurse -Force bin_release

Write-Host "Built MedicalSim3D.jar - run with: java -jar MedicalSim3D.jar"
