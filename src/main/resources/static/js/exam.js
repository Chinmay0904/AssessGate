(() => {
  const byId = (id) => document.getElementById(id);
  const config = byId("examConfig").dataset;
  const blocks = [...document.querySelectorAll("[data-question-block]")];
  const buttons = [...document.querySelectorAll("[data-goto]")];
  const modal = byId("submitModal");
  const retry = byId("retry");
  const pending = new Map();
  let current = 0;
  let saving = false;
  let submitted = false;
  let deadline = performance.now() + Number(config.expires) - Number(config.serverNow);

  function status(message, state = "") {
    byId("saveState").textContent = message;
    byId("saveState").className = "save-state " + state;
  }

  function show(index) {
    current = index;
    blocks.forEach((block, i) => {
      block.hidden = i !== index;
      buttons[i].setAttribute("aria-current", String(i === index));
    });
    window.scrollTo(0, 0);
    blocks[index].querySelector("h2").focus({ preventScroll: true });
  }

  function updateProgress() {
    let count = 0;
    blocks.forEach((block, i) => {
      const saved = !!block.querySelector(":checked") && !pending.has(block);
      if (saved) count++;
      buttons[i].classList.toggle("answered", saved);
      buttons[i].setAttribute(
        "aria-label",
        "Question " + (i + 1) + (saved ? ", saved" : pending.has(block) ? ", unsaved" : ", unanswered"),
      );
    });
    byId("answeredCount").textContent = count;
    document.querySelector("progress").value = count;
    byId("openSubmit").disabled = pending.size > 0 || submitted;
  }

  // Keep the precise failed write for retry, even if the student has since changed their mind.
  // A lost response may mean the server already committed that revision.
  async function flush() {
    if (saving || submitted) return;
    saving = true;
    retry.hidden = true;
    status("Saving…");
    try {
      while (pending.size && !submitted) {
        const [block, optionId] = pending.entries().next().value;
        const revision = Number(block.dataset.revision);
        const response = await fetch(config.saveUrl, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Accept: "application/json",
            [config.csrfHeader]: config.csrf,
          },
          body: JSON.stringify({ questionId: Number(block.dataset.questionBlock), optionId, revision }),
          signal: AbortSignal.timeout(10000),
        });
        if (submitted) return;
        if (response.redirected || [401, 403].includes(response.status)) {
          status("Session ended. Sign in again to resume.", "error");
          byId("signIn").hidden = false;
          return;
        }
        const data = await response.json();
        if (data.status === "EXPIRED") {
          submitted = true;
          location.replace(config.resultUrl);
          return;
        }
        if (!response.ok || data.status !== "IN_PROGRESS") {
          status(data.message || "Answer not saved.", "error");
          if (response.status === 409) {
            byId("reload").hidden = false;
          } else {
            retry.hidden = false;
          }
          return;
        }
        block.dataset.revision = revision + 1;
        pending.delete(block);
        const latest = Number(block.querySelector(":checked").value);
        if (latest !== optionId) pending.set(block, latest);
        updateProgress();
      }
      if (!submitted) status("All answers saved", "saved");
    } catch {
      if (!submitted) {
        status("Unsaved changes. Check your connection.", "error");
        retry.hidden = false;
      }
    } finally {
      saving = false;
    }
  }

  blocks.forEach((block, i) => {
    buttons[i].onclick = () => show(i);
    block.onchange = (event) => {
      if (!pending.has(block)) pending.set(block, Number(event.target.value));
      updateProgress();
      flush();
    };
    block.querySelectorAll("[data-nav]").forEach((button) => {
      button.onclick = () => show(current + (button.dataset.nav === "next" ? 1 : -1));
    });
  });
  byId("reload").onclick = () => location.reload();
  retry.onclick = flush;
  window.addEventListener("online", () => {
    if (pending.size) flush();
  });
  window.addEventListener("beforeunload", (event) => {
    if (pending.size && !submitted) {
      event.preventDefault();
      event.returnValue = true;
    }
  });
  window.addEventListener("pageshow", (event) => {
    if (event.persisted) location.reload();
  });

  function submit() {
    if (submitted) return;
    submitted = true;
    byId("confirmSubmit").disabled = true;
    byId("openSubmit").disabled = true;
    status("Submitting saved answers…");
    byId("submitForm").submit();
  }
  byId("openSubmit").onclick = () => {
    if (pending.size || submitted) return;
    const count = Number(byId("answeredCount").textContent);
    byId("modalAnswered").textContent = count;
    byId("modalUnanswered").textContent = blocks.length - count;
    byId("modalWarning").hidden = count === blocks.length;
    modal.showModal();
    byId("cancelSubmit").focus();
  };
  byId("cancelSubmit").onclick = () => modal.close();
  byId("confirmSubmit").onclick = () => {
    if (!pending.size) submit();
  };

  function tick() {
    const left = Math.max(0, Math.ceil((deadline - performance.now()) / 1000));
    const digits = [Math.floor(left / 60) % 60, left % 60];
    if (left >= 3600) digits.unshift(Math.floor(left / 3600));
    byId("timerValue").textContent = digits.map((n) => String(n).padStart(2, "0")).join(":");
    byId("timer").classList.toggle("warning", left <= 300 && left > 60);
    byId("timer").classList.toggle("critical", left <= 60);
    if (!left) submit();
  }
  // Reconcile after sleep without consulting the user's wall clock.
  async function syncTime() {
    if (submitted || document.hidden) return;
    try {
      const response = await fetch(config.timeUrl, { cache: "no-store" });
      if (response.redirected || !response.ok) return;
      const { remainingMillis } = await response.json();
      deadline = Math.min(deadline, performance.now() + remainingMillis);
      tick();
    } catch {
      // Keep the monotonic countdown running while offline.
    }
  }
  document.addEventListener("visibilitychange", syncTime);
  setInterval(syncTime, 60000);
  setInterval(tick, 500);
  buttons[0].setAttribute("aria-current", "true");
  updateProgress();
  tick();
})();
