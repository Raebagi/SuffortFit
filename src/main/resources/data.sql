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

-- Second review: retain the original version and attach source-grounded summaries to version 2.
INSERT INTO evidence_chunk(id,program_version_id,ordinal,text)
SELECT '00000000-0000-4000-8000-000000000004',id,1,raw_text FROM program_version WHERE version_number=1
AND id='00000000-0000-4000-8000-000000000003';

INSERT INTO program_version(id,program_id,version_number,content_hash,title,agency,category,raw_text,
    official_url,period_type,start_date,end_date,timezone,verification_status,requirements_complete,last_verified_at)
SELECT '00000000-0000-4000-8000-000000000005',program_id,2,
    RAWTOHEX(HASH('SHA-256',STRINGTOUTF8(raw_text || CHAR(10) || extract_text))),title,agency,category,
    raw_text || CHAR(10) || extract_text,official_url,period_type,start_date,end_date,timezone,
    'REVIEWED',false,TIMESTAMP WITH TIME ZONE '2026-12-04 02:42:00+09:00'
FROM program_version CROSS JOIN (VALUES ('온라인 신청(복지로), 오프라인 신청(관할동 행정복지센터)')) AS reviewed(extract_text)
WHERE id='00000000-0000-4000-8000-000000000003';

INSERT INTO evidence_chunk(id,program_version_id,ordinal,text) VALUES
('00000000-0000-4000-8000-000000000006','00000000-0000-4000-8000-000000000005',1,
 '지원 대상 요약 · 2026년 신청 가능 출생연도는 1991~2007년입니다. 부모와 따로 거주하는 무주택 청년을 대상으로 하며 청년가구와 원가구의 소득·재산 요건도 확인합니다.'),
('00000000-0000-4000-8000-000000000007','00000000-0000-4000-8000-000000000005',2,
 '지원 내용 요약 · 임차료를 월 최대 20만 원까지, 최장 24개월 지원합니다. 공고에는 생애 1회 지원으로 안내되어 있습니다.'),
('00000000-0000-4000-8000-000000000008','00000000-0000-4000-8000-000000000005',3,
 '신청 방법 요약 · 복지로에서 온라인으로 신청하거나 관할 동 행정복지센터를 방문하는 방식입니다. 제출 서류는 원문의 첨부 공고문에서 확인하세요.');

UPDATE program SET current_version_id='00000000-0000-4000-8000-000000000005'
WHERE id='00000000-0000-4000-8000-000000000002';

-- Reviewed public service instructions. The application board also contains private applicant posts.
INSERT INTO data_source(id,name,base_url,enabled)
VALUES ('00000000-0000-4000-8000-000000000011','안산시 일자리센터','https://www.ansan.go.kr',true);
INSERT INTO program(id,source_id,external_id)
VALUES ('00000000-0000-4000-8000-000000000012','00000000-0000-4000-8000-000000000011','B0627/2026');
INSERT INTO program_version(id,program_id,version_number,content_hash,title,agency,category,raw_text,official_url,
    period_type,start_date,timezone,verification_status,requirements_complete,last_verified_at)
SELECT '00000000-0000-4000-8000-000000000013','00000000-0000-4000-8000-000000000012',1,
    RAWTOHEX(HASH('SHA-256',STRINGTOUTF8(extract_text))),'2026년 청년취업 면접복장 무료대여','안산시 일자리센터',
    'EMPLOYMENT',extract_text,'https://www.ansan.go.kr/www/common/bbs/selectPageListBbs.do?bbs_code=B0627',
    'ROLLING',DATE '2026-01-07','Asia/Seoul','REVIEWED',false,TIMESTAMP WITH TIME ZONE '2026-12-04 03:00:00+09:00'
FROM (VALUES ('안산시 주민등록 18~39세 청년 대상. 면접 일정과 구직인증번호 확인. 예산 소진 시 종료.')) AS reviewed(extract_text);
UPDATE program SET current_version_id='00000000-0000-4000-8000-000000000013'
WHERE id='00000000-0000-4000-8000-000000000012';
INSERT INTO evidence_chunk(id,program_version_id,ordinal,text) VALUES
('00000000-0000-4000-8000-000000000014','00000000-0000-4000-8000-000000000013',1,
 '안산시에 주민등록을 둔 18~39세 청년의 면접복장을 연간 최대 3회 대여합니다.'),
('00000000-0000-4000-8000-000000000015','00000000-0000-4000-8000-000000000013',2,
 '휴일을 제외하고 면접 3일 전까지 신청할 수 있도록 면접일, 회사 정보, 구직인증번호를 준비하세요.'),
('00000000-0000-4000-8000-000000000016','00000000-0000-4000-8000-000000000013',3,
 '예산 소진 시 종료됩니다. 시청 신청 게시판에서 접수 가능 여부를 확인하세요. 승인 후 받은 쿠폰으로 대여를 예약합니다.');
INSERT INTO region(code,name) VALUES ('ANSAN','안산시');
INSERT INTO program_region(program_version_id,region_code) VALUES
('00000000-0000-4000-8000-000000000005','ANSAN'),
('00000000-0000-4000-8000-000000000013','ANSAN');

-- The reviewed interview clothing service accepts requests on its official application board.
UPDATE program_version SET application_url=official_url
WHERE id='00000000-0000-4000-8000-000000000013';
