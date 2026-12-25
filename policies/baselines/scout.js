// Map the visible dirt trail from ordinary first-hit rays. Follow adjacent
// footprints in order, keeping to the middle of the ledge at each turn.
const trail = new Map(), visited = new Set();
const key = (x,z) => x + "," + z;
let current, next, goal, look = 0;
function act(o) {
  const [x,y,z] = o.position;
  if (!current) current = [Math.floor(x),Math.floor(y)-1,Math.floor(z)];
  for (const [,,p,state] of o.rays)
    if (state.includes("coarse_dirt")) trail.set(key(p[0],p[2]),p);
  if (o.wool) goal = o.wool;
  if (goal) {
    const [dx,dy,dz] = goal.map((v,i) => v+0.5-o.eye[i]);
    if (Math.hypot(dx,dy,dz) < 4.25 && o.ground) {
      const aimed = o.aim && o.aim.every((v,i) => v === goal[i]);
      return {yaw:-Math.atan2(dx,dz)*180/Math.PI,
              pitch:-Math.atan2(dy,Math.hypot(dx,dz))*180/Math.PI,attack:!!aimed};
    }
  }
  if (next && Math.hypot(next[0]+0.5-x,next[2]+0.5-z)<0.35 && y>=next[1]+0.95) {
    current=next;
    next=null;
  }
  visited.add(key(current[0],current[2]));
  if (!next) {
    for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
      const k=key(current[0]+dx,current[2]+dz);
      if (!visited.has(k) && trail.has(k)) { next=trail.get(k); break; }
    }
  }
  if (!next) {
    look=(look+90)%360;
    return {yaw:look};
  }
  const dx=next[0]+0.5-x, dz=next[2]+0.5-z;
  return {yaw:-Math.atan2(dx,dz)*180/Math.PI,forward:1,
          jump:o.ground && (next[1]+1>y+0.1 || o.wall)};
}
