$(function () {
  'use strict';

  const money = n => n.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  const csrfHeader = $('meta[name=_csrf_header]').attr('content');
  const csrfToken = $('meta[name=_csrf]').attr('content');

  $('.auto-submit').on('change', function () { this.form.submit(); });

  // ---- line items -------------------------------------------------------------------------

  const $lines = $('#lines tbody');

  function recalculate() {
    let total = 0;
    $lines.find('tr').each(function () {
      const amount = Math.round((+$(this).find('[data-field=quantity]').val() || 0)
        * (+$(this).find('[data-field=unitPrice]').val() || 0) * 100) / 100;
      total += amount;
      $(this).find('.amount').text(money(amount));
    });
    $('#total').text(money(total));
  }

  // Spring binds items[0], items[1], ... so the indexes must stay contiguous.
  function renumber() {
    $lines.find('tr').each(function (index) {
      $(this).find('[data-field]').each(function () {
        this.name = 'items[' + index + '].' + $(this).data('field');
      });
    });
    recalculate();
  }

  $('#add-line').on('click', function () {
    const $row = $lines.find('tr').last().clone();
    $row.find('input').val('');
    $lines.append($row);
    renumber();
    $row.find('input').first().trigger('focus');
  });
  $lines.on('click', '.remove-line', function () {
    if ($lines.find('tr').length > 1) {
      $(this).closest('tr').remove();
    } else {
      $(this).closest('tr').find('input').val('');
    }
    renumber();
  });
  $lines.on('input', 'input', recalculate);
  if ($lines.length) recalculate();

  // ---- printing ---------------------------------------------------------------------------

  const $panel = $('#print-panel');
  if (!$panel.length) return;

  function show(kind, text) {
    $('#print-status').removeClass('d-none alert-info alert-success alert-danger alert-warning')
      .addClass('alert-' + kind).text(text);
  }

  function setBusy(busy) {
    $('#qz-find, #pdf-download').prop('disabled', busy);
    $('#qz-print').prop('disabled', busy || !$('#printer').val());
  }

  function reasonMissing() {
    const $reason = $('#reason');
    if ($reason.length && !$reason.val().trim()) {
      show('warning', 'Enter a reason for the reprint first.');
      $reason.trigger('focus');
      return true;
    }
    return false;
  }

  function issueCopy(method, printerName) {
    return new Promise((resolve, reject) => {
      $.ajax({
        url: $panel.data('url'),
        method: 'POST',
        headers: { [csrfHeader]: csrfToken },
        data: { method: method, printerName: printerName, reason: $('#reason').val() },
        dataType: 'json'
      }).done(resolve).fail(xhr => reject(new Error(
        (xhr.responseJSON && xhr.responseJSON.message) || 'The server refused the request (' + xhr.status + ').')));
    });
  }

  function save(copy) {
    const bytes = Uint8Array.from(atob(copy.pdf), c => c.charCodeAt(0));
    const url = URL.createObjectURL(new Blob([bytes], { type: 'application/pdf' }));
    const link = $('<a>').attr({ href: url, download: copy.fileName }).appendTo('body');
    link[0].click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 60000);
  }

  // After a copy is issued the page is stale (count, history), so offer a refresh.
  function finished(kind, text, copy) {
    show(kind, text + ' ');
    const $status = $('#print-status');
    if (copy) {
      $('<button type="button" class="btn btn-sm btn-outline-dark ms-2">Save this copy as PDF</button>')
        .on('click', () => save(copy)).appendTo($status);
    }
    $('<button type="button" class="btn btn-sm btn-dark ms-2">Refresh history</button>')
      .on('click', () => location.reload()).appendTo($status);
  }

  $('#pdf-download').on('click', async function () {
    if (reasonMissing()) return;
    setBusy(true);
    try {
      const copy = await issueCopy('DOWNLOAD');
      save(copy);
      finished('success', copy.copyLabel + ' downloaded as ' + copy.fileName + '.', copy);
    } catch (e) {
      show('danger', e.message);
      setBusy(false);
    }
  });

  if (typeof qz === 'undefined') return;

  if ($panel.data('signed') === true) {
    qz.security.setCertificatePromise((resolve, reject) => {
      fetch('/qz/certificate').then(r => r.ok ? r.text().then(resolve) : reject(r.statusText), reject);
    });
    qz.security.setSignatureAlgorithm('SHA512');
    qz.security.setSignaturePromise(toSign => (resolve, reject) => {
      fetch('/qz/sign', { method: 'POST', body: toSign,
        headers: { 'Content-Type': 'text/plain', [csrfHeader]: csrfToken } })
        .then(r => r.ok ? r.text().then(resolve) : reject(r.statusText), reject);
    });
  }

  // Only this machine: the library's default also tries the public name localhost.qz.io, which
  // can hang. The timeout leaves room to answer QZ Tray's permission prompt.
  let connecting;
  function connect() {
    if (!connecting) {
      connecting = qz.websocket.isActive() ? Promise.resolve()
        : qz.websocket.connect({ host: 'localhost', retries: 0 });
      connecting.then(() => { connecting = null; }, () => { connecting = null; });
    }
    return Promise.race([connecting, new Promise((resolve, reject) =>
      setTimeout(() => reject(new Error('timed out')), 30000))]);
  }

  const unavailable = 'QZ Tray is not reachable. Start it and try again, or use Download PDF. No copy was issued.';

  $('#qz-find').on('click', async function () {
    setBusy(true);
    show('info', 'Connecting to QZ Tray… allow the request if it asks.');
    try {
      await connect();
      const printers = await qz.printers.find();
      const $printer = $('#printer').empty().append($('<option value="">').text('Choose a printer'));
      printers.forEach(name => $printer.append($('<option>').val(name).text(name)));
      $printer.prop('disabled', false);
      show('success', 'Connected. ' + printers.length + ' printer(s) found.');
    } catch (e) {
      show('danger', unavailable + ' (' + e.message + ')');
    }
    setBusy(false);
  });

  $('#printer').on('change', () => setBusy(false));

  $('#qz-print').on('click', async function () {
    const printer = $('#printer').val();
    if (!printer || reasonMissing()) return;
    setBusy(true);
    let copy;
    try {
      // Connect before issuing, so an unavailable QZ Tray never uses up a copy number.
      await connect();
    } catch (e) {
      show('danger', unavailable + ' (' + e.message + ')');
      setBusy(false);
      return;
    }
    try {
      copy = await issueCopy('QZ', printer);
      await qz.print(qz.configs.create(printer, { jobName: copy.fileName }),
        [{ type: 'pixel', format: 'pdf', flavor: 'base64', data: copy.pdf }]);
      finished('success', copy.copyLabel + ' sent to ' + printer + '.', copy);
    } catch (e) {
      if (copy) {
        finished('warning', copy.copyLabel + ' was issued and recorded, but printing failed: ' + e.message
          + ' Save the same copy as PDF instead.', copy);
      } else {
        show('danger', e.message);
        setBusy(false);
      }
    }
  });
});
