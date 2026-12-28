<template>
  <main class="auth-page">
    <section class="auth-page__hero">
      <div class="wordmark"><img src="/midi.png" alt="" />Mimo</div>
      <div class="cover">
        <h1>从一张卡片，到一次交付。</h1>
        <p>分派任务、跟踪迭代，让每次验收都有据可查。</p>
        <img class="scene" src="/dispatch.png" alt="信鸽米递穿梭在团队的任务看板之间" />
      </div>
      <footer>需求管理<span/>迭代看板<span/>验收与复盘</footer>
    </section>
    <section class="auth-page__form-side">
      <div class="auth-page__form-wrapper"><slot /></div>
    </section>
  </main>
</template>

<style scoped>
.auth-page { display:grid; grid-template-columns: 55fr 45fr; min-height:100dvh; background:var(--bg-card) }
.auth-page__hero {
  display:flex; flex-direction:column; justify-content:space-between; gap:32px;
  padding:clamp(24px,4vw,68px); color:#fff1d7; background:#003e3d; overflow:hidden;
}
.wordmark { display:flex;align-items:center;gap:12px;font-size:28px;font-weight:800;letter-spacing:-1px }
.wordmark img { width:46px; border:2px solid #ffedd3; border-radius:50% }
.cover h1 { font-size:clamp(28px,3vw,58px);line-height:1.35 }
.cover p { margin:12px 0 28px; color:#cae5d9; line-height:1.8 }
.scene { display:block; width:116%; margin-left:-8%; max-height:51vh; object-fit:contain; mask-image:linear-gradient(transparent,#000 9%,#000 91%,transparent) }
footer { display:flex; gap:14px; align-items:center; font-size:13px; letter-spacing:1px }
footer span { background:#ff9355; width:6px; height:6px; border-radius:50% }
.auth-page__form-side { display:grid;place-items:center; padding:40px 8% }
.auth-page__form-wrapper { width:min(100%,390px); min-width:0 }
@media(max-width:800px){
  .auth-page { grid-template-columns:100%; grid-template-rows:auto 1fr }
  .auth-page__hero { position:relative;gap:12px;padding:22px }
  .cover h1 { font-size:clamp(16px,3vw,24px) }
  .cover p,footer { display:none }
  .scene { position:absolute; right:0;top:0;width:35%;height:100%; object-fit:cover;mask-image:linear-gradient(90deg,transparent,black 30%) }
  .auth-page__form-side { padding:30px 24px }
}
</style>
