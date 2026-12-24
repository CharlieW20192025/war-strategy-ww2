const prefix='war-strategy-ww2-live-',version=prefix+'fd7c08f159ee';
const base=self.registration.scope;
const core=['index.html','field-art-0.png','field-art-1.png','field-art-2.png','field-art-3.png','horizons.png','mobile.png','battle.js','models.js','three.min.js','front.png','campaigns.png','terrain.png','units.png','manifest.json','icon-192.png','icon-512.png','idle0.webp','idle15.webp','move0.webp','move15.webp','fire0.webp','fire15.webp'];
self.addEventListener('install',event=>{
  event.waitUntil(caches.open(version).then(async c=>{
    for(const f of core){
      const url=new URL(f,base).href;
      const r=await fetch(url,{cache:'reload'});if(!r.ok)throw Error('asset '+f);
      await c.put(url,r)
    }
  }))
});
self.addEventListener('activate',event=>event.waitUntil((async()=>{
  for(const name of await caches.keys())if(name.startsWith(prefix)&&name!==version)await caches.delete(name);
  await self.clients.claim();
})()));
self.addEventListener('fetch',event=>{
 const req=event.request;
 if(req.method!=='GET'||!req.url.startsWith(base))return;
 const path=req.url.slice(base.length).split('?')[0]||'index.html';
 if(!core.includes(path)&&!/^regiments\/[a-z0-9_-]+\.webp$/.test(path))return;
 event.respondWith((async()=>{
   const c=await caches.open(version),key=new URL(path,base).href;
   const hit=await c.match(key);
   if(hit)return hit;
   const r=await fetch(req);
   if(r.ok)try{await c.put(key,r.clone())}catch{}
   return r
 })())
});
