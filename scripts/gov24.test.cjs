const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

test('정부24 목록에서 공식 링크만 가져오고 갱신 실패 시 기존 자료 유지', async () => {
    const source = fs.readFileSync(path.join(__dirname, 'import-gov24.cjs'),'utf8');
    let data = JSON.stringify([{title:'기존 항목'}]), next;
    const files = {readFile:async()=>data, writeFile:async(_,v)=>{next=v}, rename:async()=>{data=next}};
    const mock = {
        URL,URLSearchParams,AbortSignal,require:()=>files,console:{log(){},error(){}},
        process:{env:{GOV24_SERVICE_KEY:'test-key'}},
        fetch:async url=>{
            assert.equal(url.hostname,'api.odcloud.kr');
            assert.equal(url.searchParams.get('serviceKey'),'test-key');
            return {ok:true,json:async()=>({data:[
                {서비스명:'장학금',상세조회URL:'https://www.gov.kr/student',지원내용:'학비'},
                {서비스명:'잘못된 주소',상세조회URL:'https://gov.kr.example.com/'}
            ]})}
        }
    };
    await vm.runInNewContext(source,mock);
    assert.deepEqual(JSON.parse(data).map(r=>r.title),['기존 항목','장학금']);
    const saved=data;
    mock.fetch=async()=>({ok:false,status:403});
    await vm.runInNewContext(source,{...mock});
    assert.equal(mock.process.exitCode,1);
    assert.equal(data,saved);
});
