// Run before bootJar with a decoded public data API key in GOV24_SERVICE_KEY.
const fs = require('node:fs/promises');
const file = 'src/main/resources/static/gov24.json';
async function sync(){
    if (!process.env.GOV24_SERVICE_KEY) throw Error('GOV24_SERVICE_KEY is missing');
    const initial = JSON.parse(await fs.readFile(file,'utf8')).filter(r => !r.api);
    const rows = new Map(initial.map(r=>[r.title,r]));
    let count=0;
    for(let page=1;page<=100;page++){
        const url=new URL('https://api.odcloud.kr/api/gov24/v3/serviceList');
        url.search=new URLSearchParams({page,perPage:200,returnType:'JSON',serviceKey:process.env.GOV24_SERVICE_KEY});
        const response=await fetch(url,{signal:AbortSignal.timeout(20000)});
        if(!response.ok) throw Error('API HTTP '+response.status);
        const body=await response.json();
        if(!Array.isArray(body.data)) throw Error('No data');
        for(const row of body.data){
            const title=row['서비스명'];
            const link=row['상세조회URL'];
            if(!title || !/^https:\/\/([a-z0-9-]+\.)*gov\.kr\//i.test(link))continue;
            const description=[row['소관기관명'],row['서비스목적요약'] || row['지원내용'],row['신청기한']].filter(Boolean).join(' · ');
            rows.set(link,{title,url:link,description,api:true});
            count++;
        }
        if(body.data.length<200 || page*200>=body.totalCount)break;
    }
    if(!count)throw Error('No valid Government24 links');
    await fs.writeFile(file+'.tmp',JSON.stringify([...rows.values()],null,2));
    await fs.rename(file+'.tmp',file);
    console.log(rows.size+' services saved');
}
sync().catch(()=>{console.error('Government24 sync failed. Check GOV24_SERVICE_KEY and API access. Existing catalog retained.');process.exitCode=1;});
