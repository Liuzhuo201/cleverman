// skills.lookAt(eye, point) returns absolute yaw and pitch in degrees.
// skills.offset(position, origin) returns displacement, not a world position.
// skills.ray(obs, relativeYaw, pitch) returns a sampled first hit or null.
// A missing ray is unknown. A hit alone does not certify a safe landing.
const skills = Object.freeze({
  offset: (p, origin) => p.map((v,i) => v - origin[i]),
  lookAt(eye, point) {
    const [dx,dy,dz] = skills.offset(point, eye);
    return {yaw: -Math.atan2(dx,dz)*180/Math.PI,
            pitch: -Math.atan2(dy,Math.hypot(dx,dz))*180/Math.PI};
  },
  ray: (obs, yaw, pitch) => obs.rays.find(r => r[0] === yaw && r[1] === pitch) ?? null
});
