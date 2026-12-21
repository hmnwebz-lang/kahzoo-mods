const test=require('node:test'),assert=require('assert'),fs=require('fs'),{create}=require('./server');
const file='/tmp/kz-test.json';
const verify=async name=>({id:'id-'+name,name});   // stands in for Mojang
async function start(){const s=create({file,verify});await new Promise(r=>s.listen(0,r));
  const call=async(m,p,t,b)=>{const r=await fetch(`http://127.0.0.1:${s.address().port}${p}`,{method:m,headers:{authorization:'Bearer '+t},body:b&&JSON.stringify(b)});return[r.status,await r.json()]};
  const login=async n=>{const[,c]=await call('POST','/auth/challenge');return(await call('POST','/auth/verify','',{name:n,serverId:c.serverId}))[1].token};
  return{s,call,login}}
test('two accounts: auth, badges, friends, chat, persistence',async()=>{
  fs.rmSync(file,{force:true});let{s,call,login}=await start();
  assert.equal((await call('GET','/friends','nope'))[0],401);
  assert.equal((await call('POST','/auth/verify','',{name:'x',serverId:'made-up'}))[0],401);
  const a=await login('alice'),b=await login('bob');
  assert.deepEqual((await call('POST','/badges',a,{ids:['id-bob','id-stranger']}))[1].badged,['id-bob']);
  assert.equal((await call('POST','/messages',a,{to:'id-bob',text:'hi'}))[0],403);
  await call('POST','/friends/request',a,{name:'bob'});
  assert.equal((await call('GET','/friends',b))[1].incoming[0].name,'alice');
  await call('POST','/friends/accept',b,{id:'id-alice'});
  assert.equal((await call('GET','/friends',a))[1].friends[0].online,true);
  await call('POST','/messages',a,{to:'id-bob',text:'hi bob'});
  await call('POST','/messages',b,{to:'id-alice',text:'hi alice'});
  s.close();s.closeAllConnections();({s,call,login}=await start());
  const again=await login('alice');
  assert.deepEqual((await call('GET','/messages?with=id-bob',again))[1].messages.map(m=>m.text),['hi bob','hi alice']);
  s.close();s.closeAllConnections();
});
