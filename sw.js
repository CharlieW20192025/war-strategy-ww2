const prefix='war-strategy-ww2-live-',version=prefix+'b9436b81b2db';
const base=self.registration.scope;
const core=['install.html','index.html','field-art-0.png','field-art-1.png','field-art-2.png','field-art-3.png','horizons.png','mobile.png','battle.js','models.js','three.min.js','front.png','campaigns.png','terrain.png','units.png','manifest.json','icon-192.png','icon-512.png','idle0.webp','idle15.webp','move0.webp','move15.webp','fire0.webp','fire15.webp'];
const essentials=['index.html','battle.js','models.js','three.min.js','install.html','manifest.json','icon-192.png','icon-512.png'];
const armies='war-strategy-ww2-army-61478ac3270a';
const optional=core.filter(f=>!essentials.includes(f));
const absolute=f=>new URL(f,base).href;
async function cacheOne(c,f,force=false){
 const url=absolute(f);
 if(!force&&await c.match(url))return;
 const r=await fetch(url,{cache:force?'reload':'default'});
 if(!r.ok)throw Error('asset '+f);
 await c.put(url,r)
}
async function prime(c,f){
 try{await cacheOne(c,f,true)}
 catch{await cacheOne(c,f,true)}
}
self.addEventListener('install',event=>event.waitUntil((async()=>{
 const c=await caches.open(version);
 await Promise.all(essentials.map(f=>prime(c,f)));
 await self.skipWaiting();
})()));
let warming;
async function warm(){
 const c=await caches.open(version);
 let cursor=0;
 async function job(){
  while(cursor<optional.length)try{await cacheOne(c,optional[cursor++])}catch{}
 }
 await Promise.all([job(),job(),job()]);
}
function background(){return warming||(warming=warm().finally(()=>{warming=null}))}
let migrated;
self.addEventListener('message',e=>{
 if(e.data==='warm15')e.waitUntil(Promise.allSettled([background(),migrated||(migrated=upgrade())]));
});
async function upgrade(){
 const old=(await caches.keys()).filter(n=>n.startsWith(prefix)&&n!==version);
 const atlas=await caches.open(armies);
 for(const name of old){
  const source=await caches.open(name);
  for(const request of await source.keys()){
   if(!request.url.startsWith(absolute('regiments/'))||await atlas.match(request))continue;
   const r=await source.match(request);
   if(r&&r.ok)try{await atlas.put(request,r)}catch{break}
  }
  await caches.delete(name)
 }
 for(const name of await caches.keys())if(name.startsWith('war-strategy-ww2-army-')&&name!==armies)await caches.delete(name)
}
self.addEventListener('activate',e=>e.waitUntil((async()=>{
 await caches.open(armies);
 await self.clients.claim();
})()));
self.addEventListener('fetch',event=>{
 const req=event.request;
 if(req.method!=='GET'||!req.url.startsWith(base))return;
 const path=req.url.slice(base.length).split('?')[0]||'index.html';
 const army=/^regiments\/[a-z0-9_-]+\.webp$/.test(path);
 if(!army&&!core.includes(path))return;
 event.respondWith((async()=>{
   const key=absolute(path);
   let c;
   try{
    c=await caches.open(army?armies:version);
    const hit=await c.match(key);
    if(hit)return hit;
   }catch{}
   const r=await fetch(req);
   if(c&&r.ok&&r.status!==206)try{await c.put(key,r.clone())}catch{}
   return r
 })())
});
