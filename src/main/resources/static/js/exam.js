// AssessGate — timed examination engine (client side).
// The server owns the expiry time; this script only displays it and posts selections.
(function () {
    'use strict';

    var config = document.getElementById('examConfig');
    if (!config) {
        return;
    }

    var attemptId = config.dataset.attempt;
    var expiresAt = Number(config.dataset.expires);
    var serverNow = Number(config.dataset.serverNow);
    var saveUrl = config.dataset.saveUrl;
    var csrfToken = config.dataset.csrf;
    var csrfHeader = config.dataset.csrfHeader || 'X-CSRF-TOKEN';
    var resultUrl = config.dataset.resultUrl;

    // Offset between the server clock and this browser, so a wrong local clock cannot extend the exam.
    var clockOffset = serverNow - Date.now();

    var blocks = Array.prototype.slice.call(document.querySelectorAll('[data-question-block]'));
    var paletteButtons = Array.prototype.slice.call(document.querySelectorAll('#palette [data-goto]'));
    var answered = {};
    var currentIndex = 0;
    var submitted = false;

    // Seed state from what the server rendered.
    blocks.forEach(function (block) {
        var checked = block.querySelector('input[type="radio"]:checked');
        if (checked) {
            answered[checked.dataset.questionId] = checked.dataset.optionId;
        }
    });

    function updateIndicators() {
        var count = Object.keys(answered).length;
        var counter = document.getElementById('answeredCount');
        if (counter) {
            counter.textContent = String(count);
        }
        paletteButtons.forEach(function (button) {
            var block = blocks[Number(button.dataset.goto)];
            if (!block) {
                return;
            }
            var questionId = block.dataset.questionBlock;
            if (answered[questionId]) {
                button.classList.add('answered');
            } else {
                button.classList.remove('answered');
            }
        });
    }

    function showQuestion(index) {
        if (index < 0 || index >= blocks.length) {
            return;
        }
        currentIndex = index;
        blocks.forEach(function (block, position) {
            block.hidden = position !== index;
        });
        paletteButtons.forEach(function (button, position) {
            button.classList.toggle('current', position === index);
        });
        window.scrollTo({ top: 0, behavior: 'smooth' });
    }

    function setSaveState(text, state) {
        var node = document.getElementById('saveState');
        if (!node) {
            return;
        }
        node.textContent = text;
        node.className = 'save-state' + (state ? ' ' + state : '');
    }

    function saveAnswer(questionId, optionId) {
        setSaveState('Saving…', '');
        fetch(saveUrl, {
            method: 'POST',
            credentials: 'same-origin',
            headers: (function () {
                var headers = { 'Content-Type': 'application/json', 'Accept': 'application/json' };
                headers[csrfHeader] = csrfToken;
                return headers;
            }()),
            body: JSON.stringify({ questionId: Number(questionId), optionId: Number(optionId) })
        }).then(function (response) {
            return response.json().then(function (body) {
                return { ok: response.ok, body: body };
            });
        }).then(function (result) {
            if (result.ok) {
                answered[questionId] = optionId;
                updateIndicators();
                setSaveState('Answer saved', 'saved');
                return;
            }
            if (result.body && result.body.status === 'EXPIRED') {
                submitted = true;
                setSaveState('Time is up — submitting…', 'error');
                window.location.href = result.body.redirect || resultUrl;
                return;
            }
            setSaveState((result.body && result.body.message) || 'Could not save that answer', 'error');
        }).catch(function () {
            setSaveState('Connection problem — your last answer may not be saved', 'error');
        });
    }

    blocks.forEach(function (block) {
        block.querySelectorAll('input[type="radio"]').forEach(function (input) {
            input.addEventListener('change', function () {
                block.querySelectorAll('.option').forEach(function (option) {
                    option.classList.remove('selected');
                });
                var label = input.closest('.option');
                if (label) {
                    label.classList.add('selected');
                }
                saveAnswer(input.dataset.questionId, input.dataset.optionId);
            });
        });
    });

    document.querySelectorAll('[data-nav]').forEach(function (button) {
        button.addEventListener('click', function () {
            showQuestion(currentIndex + (button.dataset.nav === 'next' ? 1 : -1));
        });
    });

    paletteButtons.forEach(function (button) {
        button.addEventListener('click', function () {
            showQuestion(Number(button.dataset.goto));
        });
    });

    // ---------- countdown ----------

    var timerValue = document.getElementById('timerValue');
    var timerBox = document.getElementById('timer');

    function remainingSeconds() {
        return Math.max(0, Math.floor((expiresAt - (Date.now() + clockOffset)) / 1000));
    }

    function format(seconds) {
        var hours = Math.floor(seconds / 3600);
        var minutes = Math.floor((seconds % 3600) / 60);
        var secs = seconds % 60;
        var mm = (minutes < 10 ? '0' : '') + minutes;
        var ss = (secs < 10 ? '0' : '') + secs;
        return hours > 0 ? hours + ':' + mm + ':' + ss : mm + ':' + ss;
    }

    function autoSubmit() {
        if (submitted) {
            return;
        }
        submitted = true;
        setSaveState('Time is up — submitting your answers…', 'error');
        document.getElementById('submitForm').submit();
    }

    function tick() {
        var left = remainingSeconds();
        if (timerValue) {
            timerValue.textContent = format(left);
        }
        if (timerBox) {
            timerBox.classList.toggle('warning', left <= 300 && left > 60);
            timerBox.classList.toggle('critical', left <= 60);
        }
        if (left <= 0) {
            clearInterval(intervalId);
            autoSubmit();
        }
    }

    var intervalId = window.setInterval(tick, 1000);
    tick();

    // Re-check against the server when the tab becomes visible again.
    document.addEventListener('visibilitychange', function () {
        if (!document.hidden) {
            tick();
        }
    });

    // ---------- submission ----------

    var modal = document.getElementById('submitModal');
    var openButton = document.getElementById('openSubmit');
    var cancelButton = document.getElementById('cancelSubmit');
    var confirmButton = document.getElementById('confirmSubmit');

    function openModal() {
        var total = blocks.length;
        var done = Object.keys(answered).length;
        document.getElementById('modalAnswered').textContent = String(done);
        document.getElementById('modalUnanswered').textContent = String(total - done);
        document.getElementById('modalWarning').hidden = done === total;
        modal.classList.add('open');
        confirmButton.focus();
    }

    function closeModal() {
        modal.classList.remove('open');
        openButton.focus();
    }

    if (openButton) {
        openButton.addEventListener('click', openModal);
    }
    if (cancelButton) {
        cancelButton.addEventListener('click', closeModal);
    }
    if (confirmButton) {
        confirmButton.addEventListener('click', function () {
            submitted = true;
            confirmButton.disabled = true;
            document.getElementById('submitForm').submit();
        });
    }
    if (modal) {
        modal.addEventListener('click', function (event) {
            if (event.target === modal) {
                closeModal();
            }
        });
        document.addEventListener('keydown', function (event) {
            if (event.key === 'Escape' && modal.classList.contains('open')) {
                closeModal();
            }
        });
    }

    showQuestion(0);
    updateIndicators();
}());
