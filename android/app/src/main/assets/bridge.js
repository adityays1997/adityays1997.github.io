// Injected by the Android app after each page load. The WebView cannot "download" blob: or
// data: links, so this catches them and hands the bytes to the app, which saves them to
// Downloads/Personal ToolBox.
(function () {
  if (window.__ptbBridgeInstalled || !window.PersonalToolBoxAndroid) return;
  window.__ptbBridgeInstalled = true;
  var native = window.PersonalToolBoxAndroid;

  // Remember blobs behind object URLs, and revoke late, so a link that is clicked and
  // revoked straight away can still be saved.
  var blobs = new Map();
  var create = URL.createObjectURL.bind(URL);
  var revoke = URL.revokeObjectURL.bind(URL);
  URL.createObjectURL = function (obj) {
    var url = create(obj);
    if (obj instanceof Blob) blobs.set(url, obj);
    return url;
  };
  URL.revokeObjectURL = function (url) {
    setTimeout(function () { blobs.delete(url); revoke(url); }, 120000);
  };

  function toBase64(bytes) {
    var s = '';
    for (var i = 0; i < bytes.length; i += 0x8000) {
      s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
    }
    return btoa(s);
  }

  function nameFor(anchor, mime) {
    var n = anchor.getAttribute('download');
    if (n) return n;
    try {
      var last = new URL(anchor.href).pathname.split('/').pop();
      if (last && last.indexOf('.') > 0 && anchor.href.indexOf('blob:') !== 0) return decodeURIComponent(last);
    } catch (e) {}
    var ext = (mime || '').split('/')[1] || 'bin';
    return 'download.' + ext.split(/[;+]/)[0];
  }

  async function blobFor(href) {
    if (blobs.has(href)) return blobs.get(href);
    var res = await fetch(href);
    return await res.blob();
  }

  async function save(anchor) {
    var id = String(Date.now()) + Math.random().toString(36).slice(2);
    try {
      var blob = await blobFor(anchor.href);
      var name = nameFor(anchor, blob.type);
      if (!native.begin(id, name, blob.type || '')) return;
      var CHUNK = 768 * 1024;
      for (var off = 0; off < blob.size; off += CHUNK) {
        var buf = new Uint8Array(await blob.slice(off, off + CHUNK).arrayBuffer());
        if (!native.chunk(id, toBase64(buf))) return;
      }
      native.end(id);
    } catch (e) {
      try { native.abort(id); } catch (e2) {}
      console.error('Personal ToolBox: download failed', e);
    }
  }

  function isDownload(a) {
    if (!a || !a.href) return false;
    var h = a.href;
    if (h.indexOf('blob:') === 0 || h.indexOf('data:') === 0) return true;
    return a.hasAttribute('download') && h.indexOf(location.origin) === 0;
  }

  var click = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () {
    if (isDownload(this)) { save(this); return; }
    return click.apply(this, arguments);
  };

  var dispatch = HTMLAnchorElement.prototype.dispatchEvent;
  HTMLAnchorElement.prototype.dispatchEvent = function (ev) {
    if (ev && ev.type === 'click' && isDownload(this)) { save(this); return false; }
    return dispatch.apply(this, arguments);
  };

  document.addEventListener('click', function (ev) {
    var a = ev.target && ev.target.closest ? ev.target.closest('a') : null;
    if (a && isDownload(a)) {
      ev.preventDefault();
      ev.stopPropagation();
      save(a);
    }
  }, true);

  // window.open(blobUrl) is used by a few "open/print" buttons: save the file instead.
  var openWin = window.open;
  window.open = function (url) {
    if (typeof url === 'string' && (url.indexOf('blob:') === 0 || url.indexOf('data:') === 0)) {
      var a = document.createElement('a');
      a.href = url;
      save(a);
      return null;
    }
    return openWin.apply(window, arguments);
  };
})();
