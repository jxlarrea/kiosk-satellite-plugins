// SPDX-License-Identifier: Apache-2.0
// The waveform bent around the album art. KS supplies window.ksVisualizer.
const canvas = document.getElementById('canvas');
const cover = document.getElementById('cover');
const context = canvas.getContext('2d');
let stage = null;
let sound = null;

ksVisualizer.onstage = (next) => {
  stage = next;
  canvas.width = Math.round(stage.width * devicePixelRatio);
  canvas.height = Math.round(stage.height * devicePixelRatio);
  const { x, y, width, height } = stage.cover;
  Object.assign(cover.style, { left: `${x}px`, top: `${y}px`, width: `${width}px`, height: `${height}px` });
  draw();
};

ksVisualizer.ontrack = (track) => {
  cover.hidden = !track.cover;
  if (track.cover) cover.src = track.cover;
};

ksVisualizer.onplaying = (playing) => {
  if (!playing) { sound = null; draw(); }
};

ksVisualizer.onaudio = (frame) => { sound = frame; draw(); };

function draw() {
  if (!stage) return;
  context.setTransform(devicePixelRatio, 0, 0, devicePixelRatio, 0, 0);
  context.clearRect(0, 0, stage.width, stage.height);
  const { x, y, width, height } = stage.cover;
  const radius = Math.min(width, height) / 2;
  // The focus is the space the layout keeps free around the album art.
  const reach = Math.min(stage.focus.width, stage.focus.height) / 2 - 4;
  const wave = sound ? sound.waveformLeft : [];
  const points = 180;
  context.beginPath();
  for (let i = 0; i <= points; i++) {
    const at = i % points;
    const angle = at / points * Math.PI * 2 - Math.PI / 2;
    // The two ends of the wave meet at the top, so it is quietest there.
    const edge = Math.sin(at / points * Math.PI);
    const sample = wave.length ? wave[Math.floor(at / points * wave.length)] : 0;
    const r = Math.min(reach, radius * 1.14 + sample * (reach - radius * 1.14) * edge * stage.intensity);
    context.lineTo(x + width / 2 + Math.cos(angle) * r, y + height / 2 + Math.sin(angle) * r);
  }
  context.closePath();
  context.strokeStyle = stage.colors[0];
  context.lineWidth = 3 + (sound ? sound.onset * 4 : 0);
  context.stroke();
}
