param(
    [Parameter(Mandatory=$true)][string]$PgBin,
    [Parameter(Mandatory=$true)][string]$RunName,
    [ValidateSet(55432,55433)][int]$Port=55433
)
# Local PostgreSQL 17 only. Never reads application/Supabase config or runs a seed.
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$false
$root=(Resolve-Path (Join-Path $PSScriptRoot '..')).Path
if($RunName -notmatch '^[a-zA-Z0-9-]+$'){throw 'Invalid run name'}
$bin=(Resolve-Path $PgBin).Path
$run=Join-Path $root ".local/e2ee-migration-$RunName"
if(Test-Path -LiteralPath $run){throw 'Use a fresh run directory'}
if(!$env:PGPASSWORD){throw 'Supply local test PGPASSWORD in environment, never in arguments'}
New-Item -ItemType Directory -Path $run | Out-Null
# Restrict fixture dumps (including fixture account hashes) to the current Windows user.
$acl=Get-Acl -LiteralPath $run
$acl.SetAccessRuleProtection($true,$false)
$identity=[Security.Principal.WindowsIdentity]::GetCurrent().Name
$acl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new($identity,'FullControl','ContainerInherit,ObjectInherit','None','Allow'))
Set-Acl -LiteralPath $run -AclObject $acl
$connection=@('-h','127.0.0.1','-p',"$Port",'-U','postgres','--no-password')
function Sql([string]$db,[string]$query){
    $result=& "$bin/psql.exe" @connection -X -d $db -v ON_ERROR_STOP=1 -Atc $query 2>> (Join-Path $run 'sql-errors.log')
    if($LASTEXITCODE -ne 0){throw 'Local SQL failed; inspect private run log'}
    return $result
}
function File([string]$db,[string]$path){
    & "$bin/psql.exe" @connection -X -d $db -v ON_ERROR_STOP=1 -f $path >> (Join-Path $run 'migration.log') 2>&1
    if($LASTEXITCODE -ne 0){throw 'Local migration failed'}
}
function Create([string]$db){
    if((Sql 'postgres' "SELECT count(*) FROM pg_database WHERE datname='$db'") -ne '0'){throw "Database exists: $db; never overwritten"}
    & "$bin/createdb.exe" @connection $db
    if($LASTEXITCODE -ne 0){throw 'Creating local database failed'}
}
function Dump([string]$db,[string]$name){
    & "$bin/pg_dump.exe" @connection -d $db -Fc -f (Join-Path $run $name)
    if($LASTEXITCODE -ne 0){throw 'Dump failed'}
}
function Restore([string]$db,[string]$name){
    & "$bin/pg_restore.exe" @connection -d $db --exit-on-error --single-transaction (Join-Path $run $name) >> (Join-Path $run 'restore.log') 2>&1
    if($LASTEXITCODE -ne 0){throw 'Restore failed'}
}
function Fingerprint([string]$db){
    $values=@()
    foreach($table in (Sql $db "SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY tablename")){
        if($table -notmatch '^[a-z_][a-z0-9_]*$'){throw 'Unexpected table name'}
        $values+=Sql $db "SELECT '$table',count(*),md5(coalesce(string_agg(md5(to_jsonb(t)::text),'' ORDER BY to_jsonb(t)::text),'')) FROM public.$table t"
    }
    foreach($sequence in (Sql $db "SELECT sequencename FROM pg_sequences WHERE schemaname='public' ORDER BY sequencename")){
        if($sequence -notmatch '^[a-z_][a-z0-9_]*$'){throw 'Unexpected sequence name'}
        $values+=Sql $db "SELECT '$sequence',last_value,is_called FROM public.$sequence"
    }
    # NULL relacl and an explicit owner-only ACL are equivalent: compare acldefault.
    $values+=Sql $db "SELECT c.relname,c.relrowsecurity,coalesce(c.relacl,acldefault(c.relkind,c.relowner))::text FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind IN ('r','S') ORDER BY c.relname"
    # pg_restore distributes varchar[]::text[] casts into individual enum literals.
    # Normalize casts/parentheses ONLY for these eight known single-column enum checks;
    # keep their values, operator and column, and all other constraints unchanged.
    $values+=Sql $db "SELECT c.relname,con.conname,CASE WHEN con.conname IN ('conversation_members_role_check','conversations_type_check','friend_requests_status_check','group_events_event_type_check','spam_reports_status_check','chk_users_role','users_gender_check','users_status_check') THEN regexp_replace(pg_get_constraintdef(con.oid),'::(character varying|text)(\[\])?|[()]','','g') ELSE pg_get_constraintdef(con.oid) END FROM pg_constraint con JOIN pg_class c ON c.oid=con.conrelid WHERE con.connamespace='public'::regnamespace ORDER BY c.relname,con.conname"
    return $values -join "`n"
}
function VerifyPrivate([string]$db){
    $count=Sql $db "SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relname IN ('e2ee_devices','e2ee_groups','e2ee_epochs','e2ee_messages','e2ee_leave_requests') AND c.relrowsecurity"
    if($count -ne '5'){throw 'Missing RLS tables'}
    $leaks=Sql $db "SELECT count(*) FROM pg_tables t CROSS JOIN (VALUES ('anon'),('authenticated'),('service_role')) r(role) CROSS JOIN (VALUES ('SELECT'),('INSERT'),('UPDATE'),('DELETE'),('TRUNCATE'),('REFERENCES'),('TRIGGER')) p(privilege) WHERE t.schemaname='public' AND t.tablename LIKE 'e2ee_%' AND has_table_privilege(r.role,'public.'||t.tablename,p.privilege)"
    if($leaks -ne '0'){throw 'API privilege leak'}
    foreach($role in @('anon','authenticated','service_role')){
        & "$bin/psql.exe" @connection -X -d $db -v ON_ERROR_STOP=1 -c "SET ROLE $role; SELECT * FROM public.e2ee_groups" *> (Join-Path $run "$db-$role-denied.log")
        if($LASTEXITCODE -eq 0){throw 'API role unexpectedly read crypto metadata'}
    }
}
if((Sql 'postgres' "SHOW server_version_num") -notmatch '^17\d{4}$'){throw 'PostgreSQL 17 required'}
if((& "$bin/pg_dump.exe" --version) -notmatch 'PostgreSQL\) 17\.'){throw 'pg_dump 17 required'}
$suffix=$RunName.Replace('-','_').ToLowerInvariant()
if($suffix.Length -gt 20){throw 'Run name too long'}
$source="chatme_e2ee_mig_${suffix}";$baseline="chatme_e2ee_pre_${suffix}";$restored="chatme_e2ee_restore_${suffix}"
Create $source;Create $baseline;Create $restored
Sql 'postgres' "DO `$`$ BEGIN IF NOT EXISTS(SELECT FROM pg_roles WHERE rolname='anon') THEN CREATE ROLE anon NOLOGIN; END IF; IF NOT EXISTS(SELECT FROM pg_roles WHERE rolname='authenticated') THEN CREATE ROLE authenticated NOLOGIN; END IF; IF NOT EXISTS(SELECT FROM pg_roles WHERE rolname='service_role') THEN CREATE ROLE service_role NOLOGIN BYPASSRLS; END IF; END `$`$;" | Out-Null
foreach($f in @('01_accounts_social.sql','02_chat_groups.sql','03_activity_spam.sql','05_account_identity.sql','06_friend_pending_pair.sql','07_chat_clear_operations.sql')){File $source (Join-Path $PSScriptRoot $f)}
Sql $source "INSERT INTO users(username,password_hash,full_name,email) VALUES ('migration_fixture','fixture-not-a-login-password','Migration fixture','migration@example.invalid'); INSERT INTO conversations(name,type,is_encrypted) VALUES ('Legacy fixture','GROUP',true); INSERT INTO conversation_members(conversation_id,user_id,role) VALUES (1,1,'ADMIN'); INSERT INTO messages(conversation_id,sender_id,content) VALUES (1,1,'legacy fixture preserved');" | Out-Null
$before=Fingerprint $source;Dump $source 'before.backup';Restore $baseline 'before.backup'
$baselineFingerprint=Fingerprint $baseline
$before | Set-Content (Join-Path $run 'before-fingerprint.txt')
$baselineFingerprint | Set-Content (Join-Path $run 'baseline-restored-fingerprint.txt')
if($before -cne $baselineFingerprint){throw 'Pre-migration backup/restore differs'}
# A failure before CREATE's commit must leave no partial crypto tables.
$broken=(Get-Content (Join-Path $PSScriptRoot '08_group_epoch_v1.sql') -Raw).Replace('COMMIT;',"SELECT 1/0;`nCOMMIT;")
$brokenFile=Join-Path $run '08-intentional-failure.sql';[IO.File]::WriteAllText($brokenFile,$broken)
& "$bin/psql.exe" @connection -X -d $baseline -v ON_ERROR_STOP=1 -f $brokenFile *> (Join-Path $run 'intentional-rollback.log')
if($LASTEXITCODE -eq 0){throw 'Expected migration failure was not triggered'}
if((Sql $baseline "SELECT count(*) FROM pg_tables WHERE schemaname='public' AND tablename LIKE 'e2ee_%'") -ne '0'){throw 'Failed migration leaked partial DDL'}
if($before -cne (Fingerprint $baseline)){throw 'Failed migration changed baseline'}
# Emulate permissive defaults, including PUBLIC inheritance and BYPASSRLS API role.
Sql $source 'ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON TABLES TO PUBLIC,anon,authenticated,service_role' | Out-Null
foreach($f in @('08_group_epoch_v1.sql','09_e2ee_leave_requests.sql')){File $source (Join-Path $PSScriptRoot $f)}
VerifyPrivate $source
$after=Fingerprint $source
foreach($f in @('08_group_epoch_v1.sql','09_e2ee_leave_requests.sql','10_e2ee_acl_rls.sql')){File $source (Join-Path $PSScriptRoot $f)}
if($after -cne (Fingerprint $source)){throw 'Repeated migration changes data/schema/ACL'}
Dump $source 'after.backup';Restore $restored 'after.backup';VerifyPrivate $restored
$restoredFingerprint=Fingerprint $restored
$after | Set-Content (Join-Path $run 'after-fingerprint.txt')
$restoredFingerprint | Set-Content (Join-Path $run 'after-restored-fingerprint.txt')
if($after -cne $restoredFingerprint){throw 'Post-migration restore differs'}
if((Sql $source "SELECT count(*) FROM messages WHERE content='legacy fixture preserved'") -ne '1'){throw 'Legacy message changed'}
$before | Set-Content (Join-Path $run 'before-fingerprint.txt');$after | Set-Content (Join-Path $run 'after-fingerprint.txt')
Get-FileHash (Join-Path $run '*.backup') -Algorithm SHA256 | Format-Table -AutoSize | Out-File (Join-Path $run 'checksums.txt')
'PASS PostgreSQL 17 backup/restore before and after migration; rows, sequences, constraints, ACL and RLS match.'
'PASS 08/09 hardening before CREATE commit; repeated 08/09/10; API roles denied all seven privileges; legacy preserved.'
'PASS injected migration failure rolls back all crypto DDL and preserves baseline.'
"Evidence: $run"
