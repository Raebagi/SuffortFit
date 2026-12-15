// Run from the project root after starting the isolated demo server. Ctrl+C ends sharing.
const http = require('node:http');
const crypto = require('node:crypto');
const {spawn} = require('node:child_process');
const password = crypto.randomBytes(10).toString('hex');
const auth = 'Basic '+Buffer.from('demo:'+password).toString('base64');
const assets = new Set(['/', '/index.html','/consultation.css','/support-guides.css','/support-guides.js','/support-catalog.json','/chat.js','/notice-fit.js','/ansan-search.js','/rent-review.js','/candidate-documents.js']);
let sessions=0, messages=0;
setInterval(()=>{sessions=0; messages=0},60000).unref();
const server=http.createServer((req,res)=>{
    const stop=code=>{res.writeHead(code,{'Cache-Control':'no-store'});res.end()};
    if(req.headers.authorization!==auth){
        res.setHeader('WWW-Authenticate','Basic realm="SupportFit Demo"');
        return stop(401);
    }
    const path=req.url.split('?')[0];
    const read=['GET','HEAD'].includes(req.method);
    const allowed=read && (assets.has(path)||/^\/api\/v1\/(official-notices|ansan-notices)(\/[a-zA-Z0-9-]+)*$/.test(path));
    if(!allowed && !/^\/chat\/(sessions|policy|[a-f0-9-]{36}(\/[a-zA-Z0-9_-]+)*)$/.test(path)) return stop(404);
    if (!read && (!['POST','PATCH','PUT','DELETE'].includes(req.method) || req.headers.origin!=='https://'+req.headers.host)) return stop(403);
    if(!read && ((path==='/chat/sessions' && ++sessions>20) || (path.endsWith('/messages') && ++messages>40)))return stop(429);
    const headers={'host':'127.0.0.12:18081'};
    for(const key of ['content-type','cookie','idempotency-key','accept','if-match'])if(req.headers[key])headers[key]=req.headers[key];
    const chunks=[];
    let size=0;
    req.on('data',c=>{size+=c.length;if(size<=65536)chunks.push(c)});
    req.on('end',()=>{
        if(size>65536)return stop(413);
        headers['content-length']=size;
        const up=http.request({hostname:'127.0.0.12',port:18081,path:req.url,method:req.method,headers,timeout:35000},r=>{
            const out={'Cache-Control':'private, no-store','X-Frame-Options':'DENY','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer'};
            for(const key of ['content-type','content-disposition','retry-after','etag'])if(r.headers[key])out[key]=r.headers[key];
            if(r.headers['set-cookie'])out['set-cookie']=r.headers['set-cookie'].map(c=>c+'; Secure');
            res.writeHead(r.statusCode,out);
            r.pipe(res);
        });
        up.on('timeout',()=>up.destroy());
        up.on('error',()=>{if(!res.headersSent)stop(502);else res.destroy()});
        up.end(Buffer.concat(chunks));
    });
});
server.listen(0,'127.0.0.1',()=>{
    const local='http://127.0.0.1:'+server.address().port;
    console.log('Local gateway',local,'User: demo  Password:',password);
    const tunnel=spawn('cloudflared',['tunnel','--no-autoupdate','--protocol','http2','--url',local],{stdio:'inherit',windowsHide:true});
    tunnel.on('exit',code=>process.exit(code||0));
    process.on('exit',()=>tunnel.kill());
    process.on('SIGINT',()=>process.exit(0));
});
