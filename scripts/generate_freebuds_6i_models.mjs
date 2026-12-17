// SPDX-License-Identifier: GPL-3.0-or-later
// Original approximate FreeBuds 6i meshes. Run from repo root: node scripts/generate_freebuds_6i_models.mjs
import { mkdirSync, writeFileSync } from "node:fs";
function buildModels(){
  const out={}; const mats=[
    {name:"Graphite shell",pbrMetallicRoughness:{baseColorFactor:[.10,.105,.115,1],metallicFactor:.18,roughnessFactor:.32}},
    {name:"Gloss stem",pbrMetallicRoughness:{baseColorFactor:[.07,.075,.085,1],metallicFactor:.35,roughnessFactor:.25}},
    {name:"Silicone",pbrMetallicRoughness:{baseColorFactor:[.027,.028,.032,1],metallicFactor:0,roughnessFactor:.72}},
    {name:"Acoustic mesh",pbrMetallicRoughness:{baseColorFactor:[.012,.013,.015,1],metallicFactor:0,roughnessFactor:.85}},
    {name:"Charging contact",pbrMetallicRoughness:{baseColorFactor:[.55,.42,.22,1],metallicFactor:.65,roughnessFactor:.38}},
    {name:"Indicator",pbrMetallicRoughness:{baseColorFactor:[.08,.45,.22,1],metallicFactor:0,roughnessFactor:.4},emissiveFactor:[.03,.2,.07]},
    {name:"Case interior",pbrMetallicRoughness:{baseColorFactor:[.045,.047,.055,1],metallicFactor:0,roughnessFactor:.55}}
  ];
  function geom(rx,ry,rz,ex=1,ey=1,ez=1,nu=32,nv=20) {
    const p=[],n=[],ix=[];const pow=(x,e)=>Math.sign(x)*Math.pow(Math.abs(x),e);
    function point(u,v){const c=Math.cos(v);return [rx*pow(c,ex)*pow(Math.cos(u),ex),ry*pow(Math.sin(v),ey),rz*pow(c,ez)*pow(Math.sin(u),ez)]}
    for(let j=0;j<=nv;j++)for(let i=0;i<=nu;i++){
      let u=i/nu*2*Math.PI,v=-Math.PI/2+j/nv*Math.PI;
      const a=point(u,v),b=point(u+.0003,v),c=point(u,Math.min(Math.PI/2-.00001,v+.0003));
      const d=b.map((x,k)=>x-a[k]),e=c.map((x,k)=>x-a[k]);
      let q=[e[1]*d[2]-e[2]*d[1],e[2]*d[0]-e[0]*d[2],e[0]*d[1]-e[1]*d[0]];
      let len=Math.hypot(...q);if(len<1e-12){q=[0,Math.sign(v),0];len=1}
      if(q.reduce((sum,x,k)=>sum+x*a[k],0)<0)q=q.map(x=>-x);
      p.push(...a);n.push(...q.map(x=>x/len))
    }
    for(let j=0;j<nv;j++)for(let i=0;i<nu;i++){let a=j*(nu+1)+i,b=a+1,c=a+nu+1,d=c+1;ix.push(a,c,b,b,c,d)}
    return {p,n,ix}
  }
  function make(kind){
    const nodes=[],meshes=[],views=[],accessors=[],bytes=[],animations=[];let cursor=0;
    const pad=()=>{while(cursor%4){bytes.push(0);cursor++}};
    function acc(arr,type,components,target,indices=false,range=false){
      pad();let raw=new Uint8Array(arr.length*(indices?2:4)),dv=new DataView(raw.buffer);
      arr.forEach((v,i)=>indices?dv.setUint16(i*2,v,true):dv.setFloat32(i*4,v,true));
      let vi=views.length;views.push({buffer:0,byteOffset:cursor,byteLength:raw.length,...(target?{target}:{})});for(const v of raw)bytes.push(v);cursor+=raw.length;
      let a={bufferView:vi,componentType:indices?5123:5126,count:arr.length/components,type};
      if(range){a.min=Array(components).fill(Infinity);a.max=Array(components).fill(-Infinity);arr.forEach((v,i)=>{a.min[i%components]=Math.min(a.min[i%components],v);a.max[i%components]=Math.max(a.max[i%components],v)})}
      accessors.push(a);return accessors.length-1
    }
    const meshcache=new Map();
    function mesh(dim,ex,material){
      let key=JSON.stringify([dim,ex,material]);if(meshcache.has(key))return meshcache.get(key);
      let {p,n,ix}=geom(...dim,...ex);let m=meshes.length;meshes.push({primitives:[{attributes:{POSITION:acc(p,"VEC3",3,34962,false,true),NORMAL:acc(n,"VEC3",3,34962)},indices:acc(ix,"SCALAR",1,34963,true),material}]});meshcache.set(key,m);return m;
    }
    const quat=(axis,deg)=>{let a=deg*Math.PI/360;return [...axis.map(x=>x*Math.sin(a)),Math.cos(a)]};
    function node(name,translation=[0,0,0],children=[],m,rotation){let i=nodes.length;nodes.push({name,translation,...(children.length?{children}:{}),...(m===undefined?{}:{mesh:m}),...(rotation?{rotation}:{})});return i}
    function part(name,pos,dim,exp,mat,rotation){return node(name,pos,[],mesh(dim,exp,mat),rotation)}
    function bud(name,side,pos){
      let x=side, ch=[];
      ch.push(part("body",[0,.18,0],[.265,.30,.23],[.78,.8,.78],0,quat([0,0,1],x*17)));
      ch.push(part("stem",[x*.105,-.20,.015],[.115,.365,.115],[.50,.32,.54],1,quat([0,0,1],x*7)));
      ch.push(part("stem-cap",[x*.14,-.54,.015],[.105,.065,.105],[.55,.75,.55],0));
      ch.push(part("nozzle",[-x*.215,.17,.075],[.16,.14,.15],[.78,.8,.78],0,quat([0,0,1],x*14)));
      ch.push(part("ear-tip",[-x*.31,.17,.08],[.15,.172,.17],[.76,.74,.76],2,quat([0,0,1],x*12)));
      ch.push(part("bore",[-x*.43,.17,.08],[.037,.09,.09],[.8,.9,.9],3));
      ch.push(part("outer vent",[x*.115,.26,.201],[.042,.073,.014],[.75,.75,.75],3));
      ch.push(part("mic",[x*.13,-.42,.118],[.022,.034,.009],[1,1,1],3));
      ch.push(part("contact1",[x*.075,-.50,-.083],[.022,.03,.011],[1,1,1],4));
      ch.push(part("contact2",[x*.155,-.50,-.083],[.022,.03,.011],[1,1,1],4));
      return node(name,pos,ch)
    }
    function chargingCase(pos,open){
      const body=part("case-shell",[0,-.12,0],[.49,.34,.275],[.52,.47,.65],0);
      const seam=part("case-rim",[0,.135,0],[.475,.064,.265],[.52,.65,.65],6);
      const led=part("case-led",[0,-.08,.275],[.022,.015,.006],[1,1,1],5);
      const port=part("usb-port",[0,-.45,.0],[.07,.009,.03],[.45,.65,.55],3);
      const lidMesh=part("case-lid",[0,.12,.22],[.49,.18,.275],[.52,.55,.65],0);
      const lidInner=part("lid-inner",[0,-.01,.22],[.455,.04,.245],[.52,.55,.65],6);
      const lid=node("lid",[0,.14,-.22],[lidMesh,lidInner],undefined,quat([1,0,0],open?-80:0));
      const cs=node("case",pos,[body,seam,led,port,lid]);return {cs,lid}
    }
    let roots=[],rotators=[],lid=null;
    if(kind==="popup"){const L=bud("left",-1,[-1.26,0,0]),R=bud("right",1,[0,0,0]),C=chargingCase([1.26,-.03,0],false);roots=[L,R,C.cs];rotators=[[L,1],[R,-1]];lid=C.lid}
    else if(kind==="home"){const C=chargingCase([0,-.18,0],true),L=bud("left",-1,[-.27,.37,.06]),R=bud("right",1,[.27,.37,.06]);roots=[C.cs,L,R];rotators=[]}
    else {const B=bud(kind,kind==="left"?-1:1,[0,0,0]);roots=[B];rotators=[[B,1]]}
    const times=acc([0,.8,1.6,2.4,3.2],"SCALAR",1,0,false,true);
    const channels=[],samplers=[];
    for(const [id,dir] of rotators){let vals=[];for(let k=0;k<5;k++)vals.push(...quat([0,1,0],dir*k*90));let o=acc(vals,"VEC4",4);let si=samplers.length;samplers.push({input:times,output:o,interpolation:"LINEAR"});channels.push({sampler:si,target:{node:id,path:"rotation"}})}
    if(lid!==null){let ts=acc([0,.35,1.15,3.2],"SCALAR",1,0,false,true),vs=acc([0,0,-80,-80].flatMap(d=>quat([1,0,0],d)),"VEC4",4);let i=samplers.length;samplers.push({input:ts,output:vs,interpolation:"LINEAR"});channels.push({sampler:i,target:{node:lid,path:"rotation"}})}
    if(channels.length)animations.push({name:"Reveal",samplers,channels});
    pad();let doc={asset:{version:"2.0",generator:"LibreBuds+ original approximate procedural model"},scene:0,scenes:[{nodes:roots}],nodes,meshes,materials:mats,accessors,bufferViews:views,buffers:[{byteLength:bytes.length}],...(animations.length?{animations}:{})};
    let js=JSON.stringify(doc);while(js.length%4)js+=" ";let data=new Uint8Array(12+8+js.length+8+bytes.length),v=new DataView(data.buffer);v.setUint32(0,0x46546c67,true);v.setUint32(4,2,true);v.setUint32(8,data.length,true);v.setUint32(12,js.length,true);v.setUint32(16,0x4e4f534a,true);for(let i=0;i<js.length;i++)data[20+i]=js.charCodeAt(i);let p=20+js.length;v.setUint32(p,bytes.length,true);v.setUint32(p+4,0x004e4942,true);data.set(bytes,p+8);return data
  }
  for(const name of ["popup","home","left","right"])out[name]=make(name);
  return out
}
const dir="android/app/src/main/assets/models"; mkdirSync(dir,{recursive:true}); for(const [name,bytes] of Object.entries(buildModels()))writeFileSync(dir+"/freebuds_6i_"+name+".glb",bytes);
