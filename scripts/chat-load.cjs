// Node 22+. Only creates and deletes isolated local test sessions.
const base = process.env.SUPPORTFIT_TEST_URL || 'http://127.0.0.14:18084';
const rounds = Number(process.argv[2] || 10);
const questions = ['취업 준비가 막막한데 어디서 시작하면 좋을까요?', '안녕하세요 반가워요', '직업 교육을 받고 싶어요', '면접 준비를 도와주세요', '생활비가 부족해요'];
const sessions = [];
const samples = [], reads = [];
async function request(path, session, body, method = body ? 'POST' : 'GET') {
    const res = await fetch(base + path, {
        method, signal: AbortSignal.timeout(30000),
        headers: {'Content-Type':'application/json', Cookie:session?.cookie || '', 'Idempotency-Key':crypto.randomUUID()},
        body:body && JSON.stringify(body)
    });
    if (!res.ok) throw Error(method + ' ' + res.status);
    if (method === 'DELETE') return;
    const value = await res.json();
    if (!session) sessions.push({id:value, cookie:res.headers.get('set-cookie').split(';')[0]});
    return value;
}
function summary(values) {
    const times = [...values].sort((a,b)=>a-b);
    return {count:times.length,p95:times[Math.ceil(times.length*.95)-1],max:times.at(-1)};
}
async function run() {
    try {
        for (const q of questions) await request('/chat/sessions', null, {consent:{privacyVersion:'local-v1',accepted:true}});
        for (let i=0;i<rounds;i++) {
            const results = await Promise.allSettled(sessions.map(async (s,j)=>{
                const path = '/chat/'+s.id+'/messages';
                const start = performance.now();
                await request(path,s);
                const sent = performance.now();
                reads.push(Math.round(sent-start));
                const turn = await request(path,s,{content:questions[(i+j)%questions.length]});
                const ms = Math.round(performance.now()-sent);
                samples.push(ms);
                if (i===0) console.log(j,ms,turn.reply.modelUnavailable,turn.reply.content.slice(0,36));
                if (turn.reply.modelUnavailable || !turn.reply.content || turn.reply.content.includes('거주 지역을 아래에서 선택')) throw Error('AI unavailable');
            }));
            console.log(i+1,summary(samples));
            for (const result of results) if (result.status==='rejected') throw result.reason;
        }
        console.log('read',summary(reads),'chat',summary(samples));
        if (summary(reads).p95>1000 || summary(samples).p95>15000 || summary(samples).max>30000) throw Error('Latency target missed');
    } finally {
        await Promise.all(sessions.map(s=>request('/chat/'+s.id,s,null,'DELETE')));
    }
}
run().catch(e=>{console.error(e.message);process.exitCode=1});
