-- Manually verified extract from Ansan City's notice, not a live feed.
INSERT INTO data_source(id,name,base_url,enabled)
VALUES ('00000000-0000-4000-8000-000000000001','안산시 고시·공고','https://www.ansan.go.kr',true);

INSERT INTO program(id,source_id,external_id)
VALUES ('00000000-0000-4000-8000-000000000002','00000000-0000-4000-8000-000000000001','WWW13/1667910');

INSERT INTO program_version(id,program_id,version_number,content_hash,title,agency,category,raw_text,official_url,
    period_type,start_date,end_date,timezone,verification_status,requirements_complete,last_verified_at)
VALUES ('00000000-0000-4000-8000-000000000003','00000000-0000-4000-8000-000000000002',1,
    RAWTOHEX(HASH('SHA-256', STRINGTOUTF8('안산시 공고 제2026-709호 · 신청기간: 2026. 3. 30. ~ 2026. 5. 29.'))),
    '2026년 청년월세 지원사업 신청 안내','안산시 청년정책관','HOUSING',
    '안산시 공고 제2026-709호 · 신청기간: 2026. 3. 30. ~ 2026. 5. 29.',
    'https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code=WWW13&bbs_seq=1667910',
    'FIXED',DATE '2026-03-30',DATE '2026-05-29','Asia/Seoul','REVIEWED',false,
    TIMESTAMP WITH TIME ZONE '2026-12-01 03:41:00+09:00');

UPDATE program SET current_version_id='00000000-0000-4000-8000-000000000003'
WHERE id='00000000-0000-4000-8000-000000000002';
