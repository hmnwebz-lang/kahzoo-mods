const http=require('http'),fs=require('fs'),crypto=require('crypto');
const hash=t=>crypto.createHash('sha256').update(t).digest('hex');
async function mojang(name,serverId){
  const r=await fetch(`https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${encodeURIComponent(name)}&serverId=${serverId}`,{signal:AbortSignal.timeout(8000)});
  return r.status===200?await r.json():null;            // {id,name}
}
function create({file='data.json',verify=mojang}={}){
  const db=fs.existsSync(file)?JSON.parse(fs.readFileSync(file)):{users:{},requests:{},friends:{},messages:[]};
  const save=()=>{fs.writeFileSync(file+'.tmp',JSON.stringify(db));fs.renameSync(file+'.tmp',file)};
  const challenges=new Map(),sessions=new Map(),seen=new Map(),hits=new Map();
  const pair=(a,b)=>[a,b].sort().join(':'), online=id=>Date.now()-(seen.get(id)||0)<60000;
  const fail=(code,msg)=>{throw {code,msg}};
  const user=id=>({id,name:db.users[id].name,online:online(id)});
  const routes={
    'POST /auth/challenge':()=>{
      for(const[k,v]of challenges)if(v<Date.now())challenges.delete(k);
      if(challenges.size>10000)fail(429,'busy');
      const serverId=crypto.randomBytes(20).toString('hex');challenges.set(serverId,Date.now()+30000);return{serverId}},
    'POST /auth/verify':async(_,b)=>{
      const exp=challenges.get(b.serverId);challenges.delete(b.serverId);
      if(!exp||exp<Date.now())fail(401,'bad challenge');
      const p=await verify(String(b.name),b.serverId); if(!p)fail(401,'not verified');
      const token=crypto.randomBytes(32).toString('hex');
      db.users[p.id]={name:p.name};sessions.set(hash(token),{id:p.id,exp:Date.now()+3600000});seen.set(p.id,Date.now());save();
      return{token,id:p.id}},
    'POST /heartbeat':me=>({ok:!!me}),
    // Badge eligibility: only accounts with a live verified session
    'POST /badges':(me,b)=>({badged:(Array.isArray(b.ids)?b.ids:[]).slice(0,200).filter(online)}),
    'POST /friends/request':(me,b)=>{
      const to=Object.keys(db.users).find(i=>db.users[i].name.toLowerCase()===String(b.name).toLowerCase());
      if(!to||to===me)fail(404,'no such user');
      if(db.friends[pair(me,to)])fail(409,'already friends');
      db.requests[`${me}:${to}`]=true;save();return{ok:true}},
    'POST /friends/accept':(me,b)=>{
      if(!db.requests[`${b.id}:${me}`])fail(404,'no request');
      delete db.requests[`${b.id}:${me}`];delete db.requests[`${me}:${b.id}`];db.friends[pair(me,b.id)]=true;save();return{ok:true}},
    'GET /friends':me=>({
      friends:Object.keys(db.friends).map(k=>k.split(':')).filter(p=>p.includes(me)).map(p=>user(p[0]===me?p[1]:p[0])),
      incoming:Object.keys(db.requests).map(k=>k.split(':')).filter(p=>p[1]===me).map(p=>user(p[0]))}),
    'POST /messages':(me,b)=>{
      if(!db.friends[pair(me,b.to)])fail(403,'not friends');
      const text=String(b.text||'').trim();if(!text||text.length>500)fail(400,'bad text');
      const m={id:db.messages.length+1,from:me,to:b.to,text,at:Date.now()};db.messages.push(m);save();return m},
    'GET /messages':(me,_,q)=>({messages:db.messages.filter(m=>pair(m.from,m.to)===pair(me,q.get('with'))&&m.id>Number(q.get('after')||0)).slice(0,200)})
  };
  return http.createServer(async(req,res)=>{
    const send=(c,o)=>{res.writeHead(c,{'content-type':'application/json'});res.end(JSON.stringify(o))};
    try{
      const ip=req.socket.remoteAddress,now=Date.now(),h=hits.get(ip);
      if(!h||now-h.t>60000)hits.set(ip,{t:now,n:1});else if(++h.n>600)fail(429,'slow down');
      const url=new URL(req.url,'http://x'),route=`${req.method} ${url.pathname}`;
      if(!routes[route])fail(404,'not found');
      let raw='';for await(const c of req){raw+=c;if(raw.length>16384)fail(413,'too big')}
      let body;try{body=JSON.parse(raw||'{}')||{}}catch{fail(400,'bad json')}
      let me;
      if(!url.pathname.startsWith('/auth/')){
        const s=sessions.get(hash((req.headers.authorization||'').replace('Bearer ','')));
        if(!s||s.exp<now)fail(401,'login required');me=s.id;seen.set(me,now)}
      send(200,await routes[route](me,body,url.searchParams));
    }catch(e){send(e.code>=400?e.code:500,{error:e.msg||'server error'})}
  });
}
module.exports={create};
if(require.main===module)create({file:process.env.DATA_FILE||'data.json'}).listen(process.env.PORT||8080);
