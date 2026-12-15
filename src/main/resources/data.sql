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

-- 안산시 고시·공고에서 2026-12-08 확인한 개인 대상 모집 후보
INSERT INTO notice_discovery_candidate(source_id, external_id, title, official_url, first_seen_at, last_seen_at) VALUES
('00000000-0000-4000-8000-000000000001','WWW13/1688576','2027년 청년어촌정착지원 사업 대상자 모집 공고','https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code=WWW13&bbs_seq=1688576',TIMESTAMP WITH TIME ZONE '2026-12-08 21:56:00+09:00',TIMESTAMP WITH TIME ZONE '2026-12-08 21:56:00+09:00'),
('00000000-0000-4000-8000-000000000001','WWW13/1688191','2027년 노인일자리 및 사회활동 지원사업 참여자 모집 공고','https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code=WWW13&bbs_seq=1688191',TIMESTAMP WITH TIME ZONE '2026-12-08 21:56:00+09:00',TIMESTAMP WITH TIME ZONE '2026-12-08 21:56:00+09:00'),
('00000000-0000-4000-8000-000000000001','WWW13/1687508','2026년 장애인 자립생활 정착금 지원 대상자 모집 공고','https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code=WWW13&bbs_seq=1687508',TIMESTAMP WITH TIME ZONE '2026-12-08 21:56:00+09:00',TIMESTAMP WITH TIME ZONE '2026-12-08 21:56:00+09:00');

-- 2026-12-08 안산시 원문 검토. 접수 기간과 신청 안내는 당시 공고 버전에 보관한다.

INSERT INTO program(id,source_id,external_id)
SELECT '00000000-0000-4000-8000-000168819101',source_id,external_id FROM notice_discovery_candidate WHERE external_id='WWW13/1688191';
INSERT INTO program_version(id,program_id,version_number,content_hash,title,agency,category,raw_text,official_url,
    period_type,start_date,end_date,timezone,verification_status,requirements_complete,last_verified_at)
SELECT '00000000-0000-4000-8000-000168819102','00000000-0000-4000-8000-000168819101',1,RAWTOHEX(HASH('SHA-256',STRINGTOUTF8(summary))),title,'안산시 노인복지과','EMPLOYMENT',
    summary,official_url,'FIXED',DATE '2026-11-30',DATE '2026-12-11','Asia/Seoul','REVIEWED',false,TIMESTAMP WITH TIME ZONE '2026-12-08 22:10:00+09:00'
FROM notice_discovery_candidate CROSS JOIN (VALUES ('사업 유형별로 60세 또는 65세 이상이 대상이며 일부 유형은 연금 수급 요건도 확인합니다. 원문에 안내된 수행기관에 방문해 접수하세요.')) reviewed(summary)
WHERE external_id='WWW13/1688191';
UPDATE program SET current_version_id='00000000-0000-4000-8000-000168819102' WHERE id='00000000-0000-4000-8000-000168819101';
INSERT INTO evidence_chunk(id,program_version_id,ordinal,text) VALUES
('00000000-0000-4000-8000-000168819103','00000000-0000-4000-8000-000168819102',1,'사업 유형별로 60세 또는 65세 이상이 대상이며 일부 유형은 연금 수급 요건도 확인합니다.'),
('00000000-0000-4000-8000-000168819104','00000000-0000-4000-8000-000168819102',2,'원문에 안내된 수행기관에 방문해 접수하세요.');
INSERT INTO program_step(id,program_version_id,ordinal,title,description,evidence_chunk_id)
VALUES ('00000000-0000-4000-8000-000168819105','00000000-0000-4000-8000-000168819102',1,'방문 접수','원문에 안내된 수행기관에 방문해 접수하세요.','00000000-0000-4000-8000-000168819104');
UPDATE notice_discovery_candidate SET review_state='PUBLISHED', revision=revision+1 WHERE external_id='WWW13/1688191';
INSERT INTO evidence_chunk(id,program_version_id,ordinal,text) VALUES ('00000000-0000-4000-8000-000168819106','00000000-0000-4000-8000-000168819102',3,'참여신청서, 개인정보동의서, 주민등록등본. 수행기관 서식과 등본을 준비합니다. 해당자는 장애 증빙 또는 취업지원대상자 증명서도 확인하세요.');
INSERT INTO program_document(id,program_version_id,name,description,required,evidence_chunk_id) VALUES
('00000000-0000-4000-8000-000168819110','00000000-0000-4000-8000-000168819102','참여신청서','수행기관 서식과 등본을 준비합니다. 해당자는 장애 증빙 또는 취업지원대상자 증명서도 확인하세요.',true,'00000000-0000-4000-8000-000168819106'),
('00000000-0000-4000-8000-000168819111','00000000-0000-4000-8000-000168819102','개인정보동의서','수행기관 서식과 등본을 준비합니다. 해당자는 장애 증빙 또는 취업지원대상자 증명서도 확인하세요.',true,'00000000-0000-4000-8000-000168819106'),
('00000000-0000-4000-8000-000168819112','00000000-0000-4000-8000-000168819102','주민등록등본','수행기관 서식과 등본을 준비합니다. 해당자는 장애 증빙 또는 취업지원대상자 증명서도 확인하세요.',true,'00000000-0000-4000-8000-000168819106');

INSERT INTO program(id,source_id,external_id)
SELECT '00000000-0000-4000-8000-000168857601',source_id,external_id FROM notice_discovery_candidate WHERE external_id='WWW13/1688576';
INSERT INTO program_version(id,program_id,version_number,content_hash,title,agency,category,raw_text,official_url,
    period_type,start_date,end_date,timezone,verification_status,requirements_complete,last_verified_at)
SELECT '00000000-0000-4000-8000-000168857602','00000000-0000-4000-8000-000168857601',1,RAWTOHEX(HASH('SHA-256',STRINGTOUTF8(summary))),title,'안산시 해양수산과','STARTUP',
    summary,official_url,'FIXED',DATE '2026-11-17',DATE '2026-12-04','Asia/Seoul','REVIEWED',false,TIMESTAMP WITH TIME ZONE '2026-12-08 22:10:00+09:00'
FROM notice_discovery_candidate CROSS JOIN (VALUES ('1987~2009년생으로 수산업 경영 경력 3년 이하인 청년 또는 예정자가 대상입니다. 경영기반 지역 실거주와 주민등록, 병역 및 사업계획 심사 요건을 확인하세요. 사업 신청서와 계획서, 증빙자료를 안산시 대부해양본부 해양수산과에 방문 제출합니다. 마감일은 18시까지입니다.')) reviewed(summary)
WHERE external_id='WWW13/1688576';
UPDATE program SET current_version_id='00000000-0000-4000-8000-000168857602' WHERE id='00000000-0000-4000-8000-000168857601';
INSERT INTO evidence_chunk(id,program_version_id,ordinal,text) VALUES
('00000000-0000-4000-8000-000168857603','00000000-0000-4000-8000-000168857602',1,'1987~2009년생으로 수산업 경영 경력 3년 이하인 청년 또는 예정자가 대상입니다. 경영기반 지역 실거주와 주민등록, 병역 및 사업계획 심사 요건을 확인하세요.'),
('00000000-0000-4000-8000-000168857604','00000000-0000-4000-8000-000168857602',2,'사업 신청서와 계획서, 증빙자료를 안산시 대부해양본부 해양수산과에 방문 제출합니다. 마감일은 18시까지입니다.');
INSERT INTO program_step(id,program_version_id,ordinal,title,description,evidence_chunk_id)
VALUES ('00000000-0000-4000-8000-000168857605','00000000-0000-4000-8000-000168857602',1,'방문 접수','사업 신청서와 계획서, 증빙자료를 안산시 대부해양본부 해양수산과에 방문 제출합니다. 마감일은 18시까지입니다.','00000000-0000-4000-8000-000168857604');
UPDATE notice_discovery_candidate SET review_state='PUBLISHED', revision=revision+1 WHERE external_id='WWW13/1688576';
INSERT INTO evidence_chunk(id,program_version_id,ordinal,text) VALUES ('00000000-0000-4000-8000-000168857606','00000000-0000-4000-8000-000168857602',3,'사업 신청서, 사업계획서. 공식 첨부 서식과 증빙자료를 확인하세요.');
INSERT INTO program_document(id,program_version_id,name,description,required,evidence_chunk_id) VALUES
('00000000-0000-4000-8000-000168857610','00000000-0000-4000-8000-000168857602','사업 신청서','공식 첨부 서식과 증빙자료를 확인하세요.',true,'00000000-0000-4000-8000-000168857606'),
('00000000-0000-4000-8000-000168857611','00000000-0000-4000-8000-000168857602','사업계획서','공식 첨부 서식과 증빙자료를 확인하세요.',true,'00000000-0000-4000-8000-000168857606');

INSERT INTO program(id,source_id,external_id)
SELECT '00000000-0000-4000-8000-000168750801',source_id,external_id FROM notice_discovery_candidate WHERE external_id='WWW13/1687508';
INSERT INTO program_version(id,program_id,version_number,content_hash,title,agency,category,raw_text,official_url,
    period_type,start_date,end_date,timezone,verification_status,requirements_complete,last_verified_at)
SELECT '00000000-0000-4000-8000-000168750802','00000000-0000-4000-8000-000168750801',1,RAWTOHEX(HASH('SHA-256',STRINGTOUTF8(summary))),title,'안산시 장애인복지과','LIVING',
    summary,official_url,'FIXED',DATE '2026-11-16',DATE '2026-11-20','Asia/Seoul','REVIEWED',false,TIMESTAMP WITH TIME ZONE '2026-12-08 22:10:00+09:00'
FROM notice_discovery_candidate CROSS JOIN (VALUES ('지역사회 자립을 희망하는 장애인을 위한 정착금입니다. 세부 자격과 증빙은 첨부 공고문에서 확인하세요. 시청 본관 1층 장애인복지과에 방문해 접수합니다.')) reviewed(summary)
WHERE external_id='WWW13/1687508';
UPDATE program SET current_version_id='00000000-0000-4000-8000-000168750802' WHERE id='00000000-0000-4000-8000-000168750801';
INSERT INTO evidence_chunk(id,program_version_id,ordinal,text) VALUES
('00000000-0000-4000-8000-000168750803','00000000-0000-4000-8000-000168750802',1,'지역사회 자립을 희망하는 장애인을 위한 정착금입니다. 세부 자격과 증빙은 첨부 공고문에서 확인하세요.'),
('00000000-0000-4000-8000-000168750804','00000000-0000-4000-8000-000168750802',2,'시청 본관 1층 장애인복지과에 방문해 접수합니다.');
INSERT INTO program_step(id,program_version_id,ordinal,title,description,evidence_chunk_id)
VALUES ('00000000-0000-4000-8000-000168750805','00000000-0000-4000-8000-000168750802',1,'방문 접수','시청 본관 1층 장애인복지과에 방문해 접수합니다.','00000000-0000-4000-8000-000168750804');
UPDATE notice_discovery_candidate SET review_state='PUBLISHED', revision=revision+1 WHERE external_id='WWW13/1687508';

INSERT INTO eligibility_node(id, program_version_id, ordinal, node_type, field_key, operator, value_json, evidence_chunk_id)
VALUES ('00000000-0000-4000-8000-000168857620','00000000-0000-4000-8000-000168857602',1,'RULE',
    'birthYear','BETWEEN',JSON '{"min":1987,"max":2009}','00000000-0000-4000-8000-000168857603');
INSERT INTO program_region(program_version_id,region_code) VALUES ('00000000-0000-4000-8000-000168857602','ANSAN');
-- 모든 사업 유형의 최저 연령은 60세다. 2027년 말까지도 60세 미만이면 제외하며,
-- 이 범위에 든 경우에는 실제 기준일, 사업 유형, 연금 요건을 추가 확인한다.
INSERT INTO eligibility_node(id, program_version_id, ordinal, node_type, field_key, operator, value_json, evidence_chunk_id)
VALUES ('00000000-0000-4000-8000-000168819120','00000000-0000-4000-8000-000168819102',1,'RULE',
    'birthYear','BETWEEN',JSON '{"min":1000,"max":1967}','00000000-0000-4000-8000-000168819103');
