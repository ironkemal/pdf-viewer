// Caki <-> pdf.js köprüsü. Android tarafı window.CakiAndroid arayüzünü ekler.
(function () {
  "use strict";
  document.addEventListener("webviewerloaded", function () {
    var o = window.PDFViewerApplicationOptions;
    if (!o) return;
    o.set("disablePreferences", true);
    o.set("enableSignatureEditor", true);
    o.set("defaultUrl", "");
    o.set("disableHistory", true);
    o.set("disableRange", true);
    o.set("disableStream", true);
    o.set("sidebarViewOnLoad", 0);
    watchLoading();
  });

  // --- Tanılama: belge açılamazsa nedenini uygulamaya bildir ---------------------------
  var recentErrors = [];
  function remember(msg) {
    recentErrors.push(String(msg).slice(0, 300));
    if (recentErrors.length > 5) recentErrors.shift();
  }
  window.addEventListener("error", function (e) { remember(e.message || e.error); });
  window.addEventListener("unhandledrejection", function (e) {
    remember(e.reason && (e.reason.message || e.reason) || "promise");
  });

  function report(kind, msg) {
    var n = window.CakiAndroid;
    try {
      if (kind === "ok") n && n.onLoaded && n.onLoaded(msg);
      else n && n.onLoadError && n.onLoadError(msg + (recentErrors.length ? "\n" + recentErrors.join("\n") : ""));
    } catch (e) {}
  }


  // --- Alt düzenleme çubuğu (Geri al / Yinele / Sil / Bitti) ------------------------------
  var ICONS = {
    undo: '<svg viewBox="0 0 24 24"><path d="M12.5 8c-2.65 0-5.05 1-6.9 2.6L2 7v9h9l-3.62-3.62A7.97 7.97 0 0 1 12.5 10.5c3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z"/></svg>',
    redo: '<svg viewBox="0 0 24 24"><path d="M18.4 10.6A10.95 10.95 0 0 0 11.5 8c-4.65 0-8.58 3.03-9.96 7.22l2.36.78a8 8 0 0 1 7.6-5.5c1.95 0 3.73.72 5.12 1.88L13 16h9V7l-3.6 3.6z"/></svg>',
    del: '<svg viewBox="0 0 24 24"><path d="M6 19c0 1.1.9 2 2 2h8a2 2 0 0 0 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/></svg>',
    done: '<svg viewBox="0 0 24 24"><path d="M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z"/></svg>'
  };
  var HINTS = {
    3: "Yazı eklemek için sayfada bir yere dokunun",
    15: "Parmağınızla çizin",
    9: "Vurgulamak için metnin üzerinden geçin",
    13: "Resim ekleyin, sonra sürükleyip boyutlandırın",
    101: "İmza ekleyin, sonra yerine sürükleyin"
  };

  function setupEditBar() {
    var app = window.PDFViewerApplication;
    var bar = document.createElement("div");
    bar.id = "cakiEditBar";
    bar.hidden = true;
    bar.innerHTML =
      '<button id="cakiUndo" type="button">' + ICONS.undo + '<span>Geri al</span></button>' +
      '<button id="cakiRedo" type="button">' + ICONS.redo + '<span>Yinele</span></button>' +
      '<button id="cakiDelete" type="button" hidden>' + ICONS.del + '<span>Sil</span></button>' +
      '<button id="cakiDone" type="button" hidden>' + ICONS.done + '<span>Bitti</span></button>';
    document.body.appendChild(bar);
    var hint = document.createElement("div");
    hint.id = "cakiHint";
    hint.className = "gone";
    document.body.appendChild(hint);

    var undo = bar.querySelector("#cakiUndo"), redo = bar.querySelector("#cakiRedo"),
        del = bar.querySelector("#cakiDelete"), done = bar.querySelector("#cakiDone");
    var state = { mode: 0, canUndo: false, canRedo: false, selected: false };

    function action(name) {
      app.eventBus.dispatch("editingaction", { source: window, name: name });
    }
    undo.onclick = function () { action("undo"); };
    redo.onclick = function () { action("redo"); };
    del.onclick = function () { action("delete"); };
    done.onclick = function () {
      app.eventBus.dispatch("switchannotationeditormode", { source: window, mode: 0 });
    };

    function render() {
      var editing = state.mode > 0;
      bar.hidden = !(editing || state.canUndo || state.canRedo);
      undo.disabled = !state.canUndo;
      redo.disabled = !state.canRedo;
      redo.hidden = !state.canRedo && !editing;
      del.hidden = !state.selected;
      done.hidden = !editing;
    }

    var hintTimer = null;
    function showHint(mode) {
      var text = HINTS[mode];
      clearTimeout(hintTimer);
      if (!text) { hint.className = "gone"; return; }
      hint.textContent = text;
      hint.className = "";
      hintTimer = setTimeout(function () { hint.className = "gone"; }, 2600);
    }

    app.eventBus.on("annotationeditormodechanged", function (e) {
      state.mode = e.mode > 0 ? e.mode : 0;
      showHint(state.mode);
      render();
    });
    app.eventBus.on("annotationeditorstateschanged", function (e) {
      var d = e.details || {};
      if ("hasSomethingToUndo" in d) state.canUndo = !!d.hasSomethingToUndo;
      if ("hasSomethingToRedo" in d) state.canRedo = !!d.hasSomethingToRedo;
      if ("hasSelectedEditor" in d) state.selected = !!d.hasSelectedEditor;
      render();
    });
    window.caki.editState = function () { return JSON.stringify(state); };
  }

  function watchLoading() {
    var app = window.PDFViewerApplication;
    var done = false;
    var origDocErr = app._documentError;
    app._documentError = function (key, moreInfo) {
      if (!done) { done = true; report("error", (moreInfo && moreInfo.message) || key || "Bilinmeyen hata"); }
      return origDocErr.apply(this, arguments);
    };
    app.initializedPromise.then(function () {
      try { setupEditBar(); } catch (e) { remember("editbar: " + e); }
      app.eventBus.on("documentloaded", function () {
        done = true;
        report("ok", String(app.pagesCount || 0));
      });
    });
    setTimeout(function () {
      if (!done) { done = true; report("error", "Belge 30 saniyede yüklenemedi"); }
    }, 30000);
  }

  function native() { return window.CakiAndroid; }

  function bytesToBase64(bytes) {
    var parts = [];
    var STEP = 0x8000;
    for (var i = 0; i < bytes.length; i += STEP) {
      parts.push(String.fromCharCode.apply(null, bytes.subarray(i, i + STEP)));
    }
    return btoa(parts.join(""));
  }

  function commitEditors() {
    var app = window.PDFViewerApplication;
    try {
      // Düzenleme kipinden çıkmak, yazılmakta olan metin kutusunu/çizimi belgeye işler.
      app.eventBus.dispatch("switchannotationeditormode", { source: window, mode: 0 });
    } catch (e) {}
    return new Promise(function (r) { setTimeout(r, 150); });
  }


  // --- Türkçe (ve diğer WinAnsi dışı) karakter düzeltmesi -------------------------------
  // pdf.js metin kutusu/form değerlerini standart Helvetica ile yazar; ğ, ş, ı, İ gibi harfler
  // diğer görüntüleyicilerde kaybolur. Gerekirse kaydedilen PDF'e Liberation Sans gömülüp
  // ilgili görünümler yeniden üretilir.
  var NEEDS_UNICODE = /[^\x00-\xFF€ŠšŽžŒœŸƒˆ˜‘’‚“”„†‡•…‰‹›–—™]/;
  var LINE_FACTOR = 1.35, LINE_DESCENT_FACTOR = 0.35;

  function loadScript(src) {
    return new Promise(function (resolve, reject) {
      var s = document.createElement("script");
      s.src = src; s.onload = resolve; s.onerror = function () { reject(new Error("yüklenemedi: " + src)); };
      document.head.appendChild(s);
    });
  }

  function storageNeedsUnicode() {
    try {
      var map = window.PDFViewerApplication.pdfDocument.annotationStorage.serializable.map;
      if (!map) return false;
      var found = false;
      map.forEach(function (v) {
        if (!v) return;
        var val = v.value;
        if (Array.isArray(val)) val = val.join("\n");
        if (typeof val === "string" && NEEDS_UNICODE.test(val)) found = true;
      });
      return found;
    } catch (e) { return true; }
  }

  function parseDA(da) {
    var size = 10, color = [0, 0, 0];
    if (da) {
      var m = /([\d.]+)\s+Tf/.exec(da); if (m) size = parseFloat(m[1]) || 10;
      var c = /([\d.]+)\s+([\d.]+)\s+([\d.]+)\s+rg/.exec(da);
      if (c) color = [parseFloat(c[1]), parseFloat(c[2]), parseFloat(c[3])];
      else { var g = /([\d.]+)\s+g(\s|$)/.exec(da); if (g) { var v = parseFloat(g[1]); color = [v, v, v]; } }
    }
    return { size: size, color: color };
  }

  function rotationMatrix(rotation, w, h) {
    switch (rotation) {
      case 90: return [0, 1, -1, 0, w, 0];
      case 180: return [-1, 0, 0, -1, w, h];
      case 270: return [0, -1, 1, 0, 0, h];
      default: return null;
    }
  }

  function num(n) { return (Math.round(n * 1000) / 1000).toString(); }

  async function fixUnicode(bytes) {
    if (!window.PDFLib) await loadScript("caki/pdf-lib.min.js");
    if (!window.fontkit) await loadScript("caki/fontkit.umd.min.js");
    var L = window.PDFLib;
    var doc = await L.PDFDocument.load(bytes, { updateMetadata: false });
    doc.registerFontkit(window.fontkit);
    var fontBytes = await (await fetch("caki/LiberationSans-Regular.ttf")).arrayBuffer();
    var font = await doc.embedFont(fontBytes, { subset: true });
    var N = function (n) { return L.PDFName.of(n); };
    var changed = false;

    // 1) Form alanları
    var acro = doc.catalog.lookupMaybe(N("AcroForm"), L.PDFDict);
    if (acro) {
      var form = doc.getForm();
      var fieldsChanged = false;
      form.getFields().forEach(function (f) {
        try {
          var text = null;
          if (f instanceof L.PDFTextField) text = f.getText();
          else if (f instanceof L.PDFDropdown || f instanceof L.PDFOptionList) text = f.getSelected().join("\n");
          else return;
          var missingAp = f.acroField.getWidgets().some(function (w) { return !w.getNormalAppearance || !w.dict.get(N("AP")); });
          if (text && (NEEDS_UNICODE.test(text) || missingAp)) { f.updateAppearances(font); fieldsChanged = true; }
        } catch (e) { console.warn("alan atlandı", e); }
      });
      if (fieldsChanged) {
        changed = true;
        // Görünümleri biz ürettik; okuyucuların kendi (Türkçe harfsiz) fontlarıyla yeniden çizmesini engelle.
        acro.set(N("NeedAppearances"), L.PDFBool.False);
        var dr = acro.lookupMaybe(N("DR"), L.PDFDict);
        if (!dr) { dr = doc.context.obj({}); acro.set(N("DR"), dr); }
        var fonts = dr.lookupMaybe(N("Font"), L.PDFDict);
        if (!fonts) { fonts = doc.context.obj({}); dr.set(N("Font"), fonts); }
        fonts.set(N(font.name), font.ref);
      }
    }

    // 2) Serbest metin kutuları (FreeText)
    doc.getPages().forEach(function (page) {
      var annots = page.node.Annots();
      if (!annots) return;
      for (var i = 0; i < annots.size(); i++) {
        var a = annots.lookupMaybe(i, L.PDFDict);
        if (!a || a.get(N("Subtype")) !== N("FreeText")) continue;
        var c = a.lookup(N("Contents"));
        var text = c && c.decodeText ? c.decodeText() : null;
        if (!text || !NEEDS_UNICODE.test(text)) continue;
        var rect = a.lookup(N("Rect"), L.PDFArray).asRectangle();
        var daObj = a.lookup(N("DA"));
        var da = parseDA(daObj && daObj.decodeText ? daObj.decodeText() : "");
        var rotObj = a.lookup(N("Rotate"));
        var rotation = rotObj && rotObj.asNumber ? ((rotObj.asNumber() % 360) + 360) % 360 : 0;
        var w = rect.width, h = rect.height;
        if (rotation % 180 !== 0) { var t = w; w = h; h = t; }
        var lines = text.split(/\r\n?|\n/);
        var maxW = 0;
        lines.forEach(function (ln) { maxW = Math.max(maxW, font.widthOfTextAtSize(ln, da.size)); });
        var lineHeight = LINE_FACTOR * da.size;
        var scale = Math.min(1, maxW > w ? w / maxW : 1, lineHeight * lines.length > h ? h / (lineHeight * lines.length) : 1);
        var fs = da.size * scale, lh = lineHeight * scale;
        var ops = ["q", "0 0 " + num(w) + " " + num(h) + " re W n", "BT",
          da.color.map(num).join(" ") + " rg", "/CakiF " + num(fs) + " Tf",
          "1 0 0 1 0 " + num(h - (LINE_FACTOR - LINE_DESCENT_FACTOR) * fs) + " Tm"];
        lines.forEach(function (ln, idx) {
          if (idx > 0) ops.push("0 -" + num(lh) + " Td");
          ops.push(font.encodeText(ln).toString() + " Tj");
        });
        ops.push("ET", "Q");
        var dict = { Type: "XObject", Subtype: "Form", BBox: [0, 0, w, h], Resources: { Font: { CakiF: font.ref } } };
        var m = rotationMatrix(rotation, w, h);
        if (m) dict.Matrix = m;
        var stream = doc.context.stream(ops.join("\n"), dict);
        a.set(N("AP"), doc.context.obj({ N: doc.context.register(stream) }));
        changed = true;
      }
    });

    if (!changed) return bytes;
    return await doc.save({ useObjectStreams: false });
  }

  // --- Okuma özellikleri: gece modu, yer imleri, sayfa metni, tam ekran -----------------
  var LS_NIGHT = "caki.night", LS_MARKS = "caki.bookmarks";
  function ls(k, v) {
    try {
      if (v === undefined) return localStorage.getItem(k);
      localStorage.setItem(k, v);
    } catch (e) { return null; }
  }
  function fingerprint() {
    var d = window.PDFViewerApplication && window.PDFViewerApplication.pdfDocument;
    return d && d.fingerprints ? d.fingerprints[0] : null;
  }
  function allMarks() {
    try { return JSON.parse(ls(LS_MARKS) || "{}"); } catch (e) { return {}; }
  }
  function setNight(on) {
    document.documentElement.classList.toggle("cakiNight", !!on);
    ls(LS_NIGHT, on ? "1" : "0");
    return !!on;
  }
  if (ls(LS_NIGHT) === "1") document.documentElement.classList.add("cakiNight");

  var reader = {
    isNight: function () { return document.documentElement.classList.contains("cakiNight"); },
    setNight: setNight,
    toggleNight: function () { return setNight(!reader.isNight()); },
    page: function () { var a = window.PDFViewerApplication; return a ? a.page : 1; },
    pageCount: function () { var a = window.PDFViewerApplication; return a ? a.pagesCount : 0; },
    goTo: function (n) { var a = window.PDFViewerApplication; if (a) a.page = Math.max(1, Math.min(a.pagesCount, n | 0)); },
    // Yer imleri: belge parmak izine göre saklanır
    bookmarks: function () {
      var fp = fingerprint();
      return JSON.stringify(fp ? (allMarks()[fp] || []) : []);
    },
    addBookmark: function (label) {
      var fp = fingerprint(); if (!fp) return false;
      var all = allMarks(), list = all[fp] || [], p = reader.page();
      list = list.filter(function (m) { return m.page !== p; });
      list.push({ page: p, label: label || ("Sayfa " + p), at: Date.now() });
      list.sort(function (a, b) { return a.page - b.page; });
      all[fp] = list; ls(LS_MARKS, JSON.stringify(all));
      return true;
    },
    removeBookmark: function (page) {
      var fp = fingerprint(); if (!fp) return;
      var all = allMarks();
      all[fp] = (all[fp] || []).filter(function (m) { return m.page !== page; });
      if (!all[fp].length) delete all[fp];
      ls(LS_MARKS, JSON.stringify(all));
    },
    // Sayfa metnini (sesli okuma için) Android'e gönderir: CakiAndroid.onPageText(reqId, sayfa, metin)
    pageText: function (reqId, page) {
      var a = window.PDFViewerApplication, n = native();
      a.pdfDocument.getPage(page).then(function (p) { return p.getTextContent(); }).then(function (tc) {
        var out = "", lastY = null;
        tc.items.forEach(function (it) {
          if (!("str" in it)) return;
          var y = it.transform ? it.transform[5] : null;
          if (lastY !== null && y !== null && Math.abs(y - lastY) > 2) out += it.hasEOL ? "" : " ";
          out += it.str + (it.hasEOL ? "\n" : "");
          lastY = y;
        });
        n && n.onPageText && n.onPageText(reqId, page, out.replace(/-\n(?=\p{Ll})/gu, "").replace(/\s+\n/g, "\n"));
      }).catch(function (e) {
        n && n.onPageText && n.onPageText(reqId, page, "");
      });
    },
    setFullscreen: function (on) {
      document.documentElement.classList.toggle("cakiFull", !!on);
      var vc = document.getElementById("viewerContainer");
      if (vc) vc.style.top = on ? "0px" : "";
      try { window.PDFViewerApplication.eventBus.dispatch("resize", { source: window }); } catch (e) {}
    }
  };

  window.caki = {
    reader: reader,
    isModified: function () {
      var app = window.PDFViewerApplication;
      return !!(app && app.pdfDocument && app._annotationStorageModified &&
        app.pdfDocument.annotationStorage.size > 0);
    },
    markSaved: function () {
      try { window.PDFViewerApplication.pdfDocument.annotationStorage.resetModified(); } catch (e) {}
    },
    // Formlar, metin kutuları, çizimler ve imzalar dahil PDF baytlarını Android'e gönderir.
    save: function (reqId) {
      var n = native();
      var app = window.PDFViewerApplication;
      commitEditors().then(function () {
        if (!app || !app.pdfDocument) throw new Error("Belge yüklenmedi");
        var needs = storageNeedsUnicode();
        return app.pdfDocument.saveDocument().then(function (data) {
          if (!needs) return data;
          return fixUnicode(data).catch(function (e) {
            console.warn("Unicode düzeltmesi başarısız, pdf.js çıktısı kullanılıyor", e);
            return data;
          });
        });
      }).then(function (data) {
        var CHUNK = 512 * 1024;
        n.saveBegin(reqId, data.length);
        if (!(data instanceof Uint8Array)) data = new Uint8Array(data);
      for (var i = 0; i < data.length; i += CHUNK) {
          n.saveChunk(reqId, bytesToBase64(data.subarray(i, i + CHUNK)));
        }
        n.saveEnd(reqId);
      }).catch(function (e) {
        n.saveError(reqId, String(e && e.message || e));
      });
    }
  };
})();
