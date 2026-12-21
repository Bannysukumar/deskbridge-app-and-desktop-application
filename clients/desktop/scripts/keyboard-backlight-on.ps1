# HP Victus/OMEN keyboard backlight ON via BIOS WMI (OmenMon-compatible).
# Set must use hpqBIOSInt0 — Int4/Int128 accept the write but often leave LEDs dark.
$ErrorActionPreference = 'Stop'
$sign = [byte[]](0x53, 0x45, 0x43, 0x55) # SECU
$data = [byte[]](0xE4, 0x00, 0x00, 0x00)  # backlight ON
$off  = [byte[]](0x64, 0x00, 0x00, 0x00)  # backlight OFF
$bios = Get-CimInstance -ClassName 'hpqBIntM' -Namespace 'root\wmi'

function Invoke-HpBios([uint32]$Command, [uint32]$CommandType, [byte[]]$Payload, [string]$OutSize) {
  $in = New-CimInstance -ClassName 'hpqBDataIn' -ClientOnly -Namespace 'root\wmi' -Property @{
    Command     = $Command
    CommandType = $CommandType
    hpqBData    = $Payload
    Size        = [uint32]$Payload.Length
    Sign        = $sign
  }
  $r = Invoke-CimMethod -InputObject $bios -MethodName ("hpqBIOSInt" + $OutSize) -Arguments @{ InData = [CimInstance]$in }
  $rc = 0
  if ($null -ne $r.OutData -and $null -ne $r.OutData.rwReturnCode) { $rc = [int]$r.OutData.rwReturnCode }
  elseif ($null -ne $r.rwReturnCode) { $rc = [int]$r.rwReturnCode }
  if ($rc -ne 0) { throw "HP BIOS rwReturnCode=$rc" }
  return $r
}

$null = Invoke-HpBios 0x20009 0x05 $off '0'
Start-Sleep -Milliseconds 150
$null = Invoke-HpBios 0x20009 0x05 $data '0'
$got = Invoke-HpBios 0x20009 0x04 ([byte[]](0,0,0,0)) '4'
Write-Output ("HP_WMI_OK final=0x{0:X2}" -f $got.OutData.Data[0])
