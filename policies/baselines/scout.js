// Scan all quadrants, remember visible wool, and steer toward its center.
let goal, start, scan = 0, waypoint = 0;
function act(o) {
  start ??= o.position;
  if (o.wool) goal = o.wool;
  if (!goal) {
    // Pause to scan at each waypoint of an expanding square.
    const phase = o.tick % 48;
    if (phase < 16) {
      if (phase % 4 === 0) scan = (scan + 90) % 360;
      return {yaw: scan};
    }
    const r = Math.min(14, 4 + 3*Math.floor(waypoint/4));
    const dx = start[0] + (waypoint%4<2 ? r : -r) - o.position[0];
    const dz = start[2] + ((waypoint+1)%4<2 ? r : -r) - o.position[2];
    if (Math.hypot(dx,dz)<1 || phase===47) waypoint++;
    return {yaw:-Math.atan2(dx,dz)*180/Math.PI, forward:1, jump:o.wall && o.ground};
  }
  const [dx,dy,dz] = goal.map((v,i) => v + 0.5 - o.eye[i]);
  const d = Math.hypot(dx,dz);
  const yaw = -Math.atan2(dx,dz)*180/Math.PI;
  const pitch = -Math.atan2(dy,d)*180/Math.PI;
  const aimed = o.aim && o.aim.every((v,i) => v === goal[i]);
  return {yaw,pitch,forward: d > 2.3 || (!aimed && d>1.3) ? 1 : 0,
          jump: o.ground && o.wall, attack: !!aimed};
}
