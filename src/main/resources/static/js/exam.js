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
  let flushPromise = null;
  let submitting = false;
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

  function answeredCount() {
    return blocks.filter((block) => block.querySelector(":checked")).length;
  }

  function updateFooter(answered, total) {
    const remaining = Math.max(0, total - answered);
    blocks.forEach((block, i) => {
      const submitButton = block.querySelector("[data-nav='submit']");
      const nextButton = block.querySelector("[data-nav='next']");
      const hint = block.querySelector("[data-submit-hint]");
      if (!submitButton || !nextButton || !hint) return;
      const last = i === total - 1;
      const allAnswered = total > 0 && remaining === 0;
      submitButton.hidden = !(allAnswered || last);
      nextButton.hidden = allAnswered || last;
      submitButton.disabled = allAnswered ? submitted || submitting : true;
      if (last && !allAnswered) {
        hint.hidden = false;
        hint.textContent = remaining + " unanswered";
      } else {
        hint.hidden = true;
        hint.textContent = "";
      }
      nextButton.disabled = last;
    });
  }

  function updateProgress() {
    let count = 0;
    blocks.forEach((block, i) => {
      const chosen = !!block.querySelector(":checked");
      const saved = chosen && !pending.has(block);
      if (chosen) count++;
      buttons[i].classList.toggle("answered", chosen);
      buttons[i].setAttribute(
        "aria-label",
        "Question " + (i + 1) + (chosen ? (saved ? ", saved" : ", unsaved") : ", unanswered"),
      );
    });
    byId("answeredCount").textContent = count;
    document.querySelector("progress").value = count;
    byId("openSubmit").disabled = pending.size > 0 || submitting || submitted;
    updateFooter(count, blocks.length);
  }

  function setBusy(busy) {
    submitting = busy;
    document.querySelectorAll("[data-nav='submit']").forEach((button) => {
      const label = button.querySelector(".submit-label");
      if (label) label.textContent = busy ? "Submitting…" : "Submit test";
      button.setAttribute("aria-busy", String(busy));
      if (busy) button.disabled = true;
    });
    byId("openSubmit").disabled = busy || pending.size > 0 || submitted;
    byId("openSubmit").setAttribute("aria-busy", String(busy));
    byId("confirmSubmit").disabled = busy || submitted;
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

  function startFlush() {
    if (!flushPromise) {
      flushPromise = flush().finally(() => {
        flushPromise = null;
      });
    }
    return flushPromise;
  }

  blocks.forEach((block, i) => {
    buttons[i].onclick = () => show(i);
    block.onchange = (event) => {
      if (submitting || submitted) return;
      if (!pending.has(block)) pending.set(block, Number(event.target.value));
      updateProgress();
      startFlush();
    };
    block.querySelectorAll("[data-nav]").forEach((button) => {
      if (button.dataset.nav === "submit") return;
      button.onclick = () => show(current + (button.dataset.nav === "next" ? 1 : -1));
    });
  });
  blocks.forEach((block) => {
    const submitButton = block.querySelector("[data-nav='submit']");
    if (submitButton) submitButton.onclick = () => submit();
  });
  byId("reload").onclick = () => location.reload();
  retry.onclick = () => startFlush();
  window.addEventListener("online", () => {
    if (pending.size) startFlush();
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

  async function submit({ flushFirst = true, force = false } = {}) {
    if (submitted || (submitting && !force)) return;
    if (flushFirst && pending.size) {
      setBusy(true);
      status("Saving your last answer…");
      await startFlush();
      if (submitted) return;
      if (pending.size) {
        setBusy(false);
        updateProgress();
        status("Your last answer is not saved yet. Retry, then submit again.", "error");
        return;
      }
    }
    submitted = true;
    setBusy(true);
    status("Submitting…");
    byId("submitForm").submit();
  }
  byId("openSubmit").onclick = () => {
    if (pending.size || submitting || submitted) return;
    const count = answeredCount();
    byId("modalAnswered").textContent = count;
    byId("modalUnanswered").textContent = blocks.length - count;
    byId("modalWarning").hidden = count === blocks.length;
    modal.showModal();
    byId("cancelSubmit").focus();
  };
  byId("cancelSubmit").onclick = () => modal.close();
  byId("confirmSubmit").onclick = () => {
    modal.close();
    submit();
  };

  function tick() {
    const left = Math.max(0, Math.ceil((deadline - performance.now()) / 1000));
    const digits = [Math.floor(left / 60) % 60, left % 60];
    if (left >= 3600) digits.unshift(Math.floor(left / 3600));
    byId("timerValue").textContent = digits.map((n) => String(n).padStart(2, "0")).join(":");
    byId("timer").classList.toggle("warning", left <= 300 && left > 60);
    byId("timer").classList.toggle("critical", left <= 60);
    if (!left) submit({ flushFirst: false, force: true });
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
