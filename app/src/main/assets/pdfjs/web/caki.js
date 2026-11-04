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

  function watchLoading() {
    var app = window.PDFViewerApplication;
    var done = false;
    var origDocErr = app._documentError;
    app._documentError = function (key, moreInfo) {
      if (!done) { done = true; report("error", (moreInfo && moreInfo.message) || key || "Bilinmeyen hata"); }
      return origDocErr.apply(this, arguments);
    };
    app.initializedPromise.then(function () {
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

  window.caki = {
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
