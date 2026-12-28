<template>
  <svg class="delivery" viewBox="0 0 760 440" role="img" aria-label="信鸽米递在两块看板间送达任务，卡片逐一完成">
    <defs>
      <pattern id="sky-grid" width="28" height="28" patternUnits="userSpaceOnUse">
        <circle cx="2" cy="2" r="1" fill="#bae4cf" opacity=".21" />
      </pattern>
      <radialGradient id="sky-light">
        <stop stop-color="#167267" />
        <stop offset="1" stop-color="#003e3d" />
      </radialGradient>
      <g id="spark">
        <path d="M0-13 Q1-1 10 0 Q1 1 0 13 Q-1 1-10 0 Q-1-1 0-13" fill="#ffbc71" />
      </g>
      <g id="cloud" fill="none" stroke="#609e8e" stroke-width="2" stroke-linecap="round">
        <path d="M0 0h94m-82-8h70c-3-11-12-15-23-12C52-44 21-37 22-16q-8 0-10 8" />
      </g>
      <g id="board">
        <rect x="5" y="8" width="153" height="120" rx="13" fill="#072f35" />
        <rect width="153" height="120" rx="13" fill="#fff0d3" />
        <circle cx="17" cy="16" r="4" fill="#f58b45" />
        <path d="M30 16h47" stroke="#164647" stroke-width="5" stroke-linecap="round" />
        <path d="M12 30h129M55 40v66M99 40v66" stroke="#d3d9ba" stroke-width="2" />
        <g fill="#86bca5">
          <rect x="12" y="41" width="35" height="23" rx="4" />
          <rect x="63" y="41" width="28" height="38" rx="4" />
          <rect x="107" y="41" width="34" height="23" rx="4" />
        </g>
        <path d="m117 52 5 5 9-10" fill="none" stroke="white" stroke-width="3" stroke-linecap="round" />
      </g>
    </defs>
    <ellipse cx="380" cy="214" rx="380" ry="216" fill="url(#sky-light)" />
    <rect x="38" y="30" width="684" height="380" fill="url(#sky-grid)" />
    <g class="clouds">
      <use href="#cloud" x="78" y="135" />
      <use href="#cloud" x="530" y="77" />
      <use href="#cloud" x="390" y="411" />
    </g>
    <g class="stars">
      <use href="#spark" x="194" y="67" />
      <use href="#spark" x="528" y="271" />
      <use href="#spark" x="283" y="374" />
      <use href="#spark" x="683" y="330" />
    </g>
    <path class="trail" d="M65 322C107 422 341 319 219 267C118 224 211 403 484 337S661 145 702 109" />
    <g transform="translate(39 229) rotate(-9 76 60)">
      <g class="float">
        <use href="#board" />
        <rect class="sorting" x="12" y="84" width="35" height="22" rx="4" fill="#f7813b" />
      </g>
    </g>
    <g transform="translate(562 122) rotate(8 76 60)">
      <g class="float destination">
        <use href="#board" />
        <rect x="107" y="72" width="34" height="32" rx="4" fill="#f7813b" />
        <path class="tick" d="m115 87 7 7 11-14" />
      </g>
    </g>
    <g class="courier">
      <!-- The wings pivot at the shoulders, at slightly different phases. -->
      <path class="far-wing" d="M355 206Q390 150 410 75Q433 33 441 116Q461 83 455 137Q471 127 459 156L422 211Z" fill="#a7cfbd" stroke="#102f39" stroke-width="3" />
      <path d="M301 243 212 254Q189 266 226 272Q195 290 239 290Q224 321 281 297L331 265" fill="#ffe4b8" stroke="#102f39" stroke-width="3" />
      <path d="m316 285-24 23-15 1m62-24-21 27-17 3" fill="none" stroke="#ff913b" stroke-width="8" stroke-linecap="round" />
      <path d="M259 253Q300 212 371 191Q414 179 439 138C463 101 518 111 519 153Q516 172 494 180C464 194 473 268 384 293Q305 315 259 253Z" fill="#fff1d6" stroke="#102f39" stroke-width="3" />
      <path d="M453 221Q387 301 284 268Q332 317 407 282Q441 265 453 221" fill="#f4cf96" />
      <path d="M509 148Q527 139 542 156L519 163Z" fill="#ff883d" stroke="#102f39" stroke-width="2.5" />
      <circle cx="488" cy="141" r="10" fill="#102b38" />
      <circle cx="490" cy="138" r="3" fill="white" />
      <path d="M399 183Q458 253 369 264" stroke="#075b54" stroke-width="12" fill="none" />
      <g class="wing" stroke="#102f39" stroke-width="3" stroke-linejoin="round">
        <path d="M386 204C345 189 292 69 232 46Q209 42 228 100Q184 72 202 132Q175 122 192 161Q177 167 212 193Q201 211 263 222L327 238Z" fill="#122e3d" stroke="#f9e2bd" />
        <path d="M388 205Q345 180 294 114Q244 60 254 111L278 146Q209 88 243 154L268 179Q212 146 234 184Q258 226 328 235Q355 237 388 205" fill="#ffefd0" stroke="none" />
        <path d="M275 185Q315 217 344 210M285 151Q323 192 349 192" stroke="#e3bf90" stroke-linecap="round" fill="none" />
      </g>
      <g class="bag">
        <rect x="281" y="219" width="104" height="78" rx="14" fill="#09685b" stroke="#102f39" stroke-width="4" />
        <path d="M281 236Q281 219 298 219H368Q385 219 385 236V250Q329 281 281 250Z" fill="#168b75" stroke="#102f39" stroke-width="3" />
        <path d="m320 238 10 10 19-18" stroke="#fff0d1" fill="none" stroke-width="7" stroke-linecap="round" stroke-linejoin="round" />
        <rect x="325" y="264" width="16" height="13" rx="3" fill="#f8b761" />
      </g>
    </g>
  </svg>
</template>

<style scoped>
.delivery { display:block; overflow:visible }
.wing { transform-origin:369px 204px }
.far-wing { transform-origin:398px 192px }
.bag { transform-origin:370px 225px; transform:rotate(12deg) }
.trail { stroke:#e4cf99; stroke-width:2.5; stroke-linecap:round; stroke-dasharray:5 10; fill:none }
.tick { fill:none; stroke:#fff; stroke-width:4; stroke-linecap:round; stroke-linejoin:round; stroke-dasharray:30 }
@media (prefers-reduced-motion:no-preference) {
  .wing,.far-wing { animation:flap 1.65s ease-in-out infinite }
  .far-wing { animation-delay:-.18s; animation-direction:reverse }
  .courier { animation:fly 3.3s ease-in-out infinite }
  .bag { animation:sway 3.3s ease-in-out infinite }
  .float { animation:bob 5s ease-in-out infinite }
  .destination { animation-delay:-2.5s }
  .clouds { animation:drift 13s ease-in-out infinite alternate }
  .stars { animation:glow 2.6s ease-in-out infinite alternate }
  .trail { animation:trace 3s linear infinite }
  .sorting { animation:sort 6s ease-in-out infinite }
  .tick { animation:done 6s ease-in-out infinite }
}
@keyframes flap { 0%,100% { transform:rotate(4deg) } 50% { transform:rotate(-24deg) scaleY(.72) } }
@keyframes fly { 0%,100% { transform:translate(-6px,9px) } 50% { transform:translate(8px,-12px) } }
@keyframes sway { 0%,100% { transform:rotate(8deg) } 50% { transform:rotate(17deg) } }
@keyframes bob { 50% { transform:translateY(-12px) } }
@keyframes drift { from { transform:translateX(-24px) } to { transform:translateX(24px) } }
@keyframes glow { from {opacity:.25} to {opacity:1} }
@keyframes trace { to { stroke-dashoffset:-60 } }
@keyframes sort { 0%,12% {transform:translateX(0)} 32%,48% {transform:translateX(47px)} 68%,90% {transform:translateX(94px);opacity:1} 96%,100% {transform:translateX(94px);opacity:0} }
@keyframes done { 0%,67% {stroke-dashoffset:30} 78%,95% {stroke-dashoffset:0} 100% {stroke-dashoffset:-30} }
</style>
