(function () {
  if (window.__pawdlDetectorInstalled) return;
  window.__pawdlDetectorInstalled = true;

  var MAX_BATCH = 60;
  var MIN_IMG_DIM = 180;
  var MIN_BG_DIM = 220;
  var DEBOUNCE_MS = 450;

  var BLOCKED_HOSTS = [
    'schemas.android.com',
    'w3.org',
    'ns.adobe.com',
    'xml.org',
    'xmlns.com',
    'localhost'
  ];

  var MEDIA_EXT_RE = /\.(mp4|m4v|webm|mov|mkv|avi|flv|m3u8|mpd|mp3|m4a|aac|ogg|opus|flac|wav|jpg|jpeg|png|webp|gif|avif|heic)(?:[?#]|$)/i;
  var VIDEO_EXT_RE = /\.(mp4|m4v|webm|mov|mkv|avi|flv|m3u8|mpd)(?:[?#]|$)/i;
  var AUDIO_EXT_RE = /\.(mp3|m4a|aac|ogg|opus|flac|wav)(?:[?#]|$)/i;
  var IMAGE_EXT_RE = /\.(jpg|jpeg|png|webp|gif|avif|heic)(?:[?#]|$)/i;
  var JUNK_RE = /(?:pixel|spacer|blank|1x1|tracking|beacon|favicon|sprite|loader|spinner|avatar_small|emoji)/i;

  var seen = Object.create(null);
  var pendingQueue = [];
  var flushTimer = null;
  var scanTimer = null;

  function toAbsUrl(raw) {
    if (!raw || typeof raw !== 'string') return null;
    var trimmed = raw.trim();
    if (!trimmed) return null;
    if (trimmed.indexOf('data:') === 0 || trimmed.indexOf('javascript:') === 0 || trimmed.indexOf('about:') === 0) {
      return null;
    }
    if (trimmed.indexOf('blob:') === 0) {
      return trimmed;
    }
    try {
      return new URL(trimmed, window.location.href).href;
    } catch (_) {
      return null;
    }
  }

  function isBlockedUrl(url) {
    if (!url) return true;
    var lower = url.toLowerCase();
    if (lower.indexOf('xmlns:') !== -1) return true;
    if (lower.indexOf('blob:') === 0) return false;
    try {
      var parsed = new URL(url);
      if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return true;
      var host = parsed.hostname.toLowerCase();
      if (!host || host.indexOf('.') === -1) return true;
      for (var i = 0; i < BLOCKED_HOSTS.length; i++) {
        var b = BLOCKED_HOSTS[i];
        if (host === b || host.endsWith('.' + b)) return true;
      }
      if (JUNK_RE.test(parsed.pathname) && !VIDEO_EXT_RE.test(parsed.pathname) && !AUDIO_EXT_RE.test(parsed.pathname)) {
        return true;
      }
      return false;
    } catch (_) {
      return true;
    }
  }

  function guessKind(url, mime, fallbackKind) {
    var m = (mime || '').toLowerCase();
    if (m.indexOf('video/') === 0 || m.indexOf('mpegurl') !== -1 || m.indexOf('dash+xml') !== -1) return 'video';
    if (m.indexOf('audio/') === 0) return 'audio';
    if (m.indexOf('image/') === 0) return 'image';
    if (VIDEO_EXT_RE.test(url)) return 'video';
    if (AUDIO_EXT_RE.test(url)) return 'audio';
    if (IMAGE_EXT_RE.test(url)) return 'image';
    return fallbackKind || 'unknown';
  }

  function guessTitle(url, preferred) {
    if (preferred && typeof preferred === 'string' && preferred.trim().length > 0) {
      return preferred.trim().slice(0, 120);
    }
    try {
      var seg = new URL(url).pathname.split('/').pop() || '';
      if (seg) return decodeURIComponent(seg).slice(0, 120);
    } catch (_) {}
    return (document.title || 'Media').slice(0, 120);
  }

  function flush() {
    flushTimer = null;
    if (!pendingQueue.length) return;
    var batch = pendingQueue.splice(0, MAX_BATCH);
    try {
      if (window.PawDLBridge && typeof window.PawDLBridge.reportMedia === 'function') {
        window.PawDLBridge.reportMedia(JSON.stringify(batch));
      }
    } catch (_) {}
    if (pendingQueue.length > 0) {
      flushTimer = setTimeout(flush, 120);
    }
  }

  function queueItem(rawUrl, kind, mime, title, width, height, source) {
    var abs = toAbsUrl(rawUrl);
    if (!abs || isBlockedUrl(abs)) return;
    var isBlob = abs.indexOf('blob:') === 0;
    var resolvedKind = guessKind(abs, mime, kind);
    if (resolvedKind === 'unknown' && !isBlob) return;

    var key = abs;
    if (seen[key]) return;
    seen[key] = true;

    pendingQueue.push({
      url: abs,
      kind: resolvedKind,
      mime: (mime || '').slice(0, 80),
      title: guessTitle(abs, title),
      width: width || 0,
      height: height || 0,
      isBlob: isBlob,
      source: source || 'dom',
      pageUrl: window.location.href,
      referrer: window.location.href
    });

    if (!flushTimer) {
      flushTimer = setTimeout(flush, 180);
    }
  }

  function pickBestSrcset(srcset) {
    if (!srcset || typeof srcset !== 'string') return null;
    var parts = srcset.split(',');
    var bestUrl = null;
    var bestScore = -1;
    for (var i = 0; i < parts.length; i++) {
      var tokens = parts[i].trim().split(/\s+/);
      if (!tokens[0]) continue;
      var score = 1;
      if (tokens[1]) {
        var desc = tokens[1].toLowerCase();
        if (desc.endsWith('w')) {
          score = parseInt(desc.slice(0, -1), 10) || 1;
        } else if (desc.endsWith('x')) {
          score = Math.round((parseFloat(desc.slice(0, -1)) || 1) * 1000);
        }
      }
      if (score > bestScore) {
        bestScore = score;
        bestUrl = tokens[0];
      }
    }
    return bestUrl ? { url: bestUrl, width: bestScore > 10 && bestScore < 20000 ? bestScore : 0 } : null;
  }

  function scanDom() {
    try {
      // Videos
      var videos = document.querySelectorAll('video');
      for (var i = 0; i < videos.length; i++) {
        var v = videos[i];
        var vTitle = v.getAttribute('title') || v.getAttribute('aria-label') || document.title;
        var vw = v.videoWidth || v.clientWidth || 0;
        var vh = v.videoHeight || v.clientHeight || 0;
        if (v.currentSrc) queueItem(v.currentSrc, 'video', '', vTitle, vw, vh, 'video');
        if (v.src) queueItem(v.src, 'video', '', vTitle, vw, vh, 'video');
        var vSources = v.querySelectorAll('source');
        for (var j = 0; j < vSources.length; j++) {
          var vs = vSources[j];
          queueItem(vs.src || vs.getAttribute('src'), 'video', vs.type || '', vTitle, vw, vh, 'video-source');
        }
        if (v.poster) {
          queueItem(v.poster, 'image', '', vTitle + ' poster', vw, vh, 'poster');
        }
      }

      // Audios
      var audios = document.querySelectorAll('audio');
      for (var a = 0; a < audios.length; a++) {
        var au = audios[a];
        var aTitle = au.getAttribute('title') || au.getAttribute('aria-label') || document.title;
        if (au.currentSrc) queueItem(au.currentSrc, 'audio', '', aTitle, 0, 0, 'audio');
        if (au.src) queueItem(au.src, 'audio', '', aTitle, 0, 0, 'audio');
        var aSources = au.querySelectorAll('source');
        for (var b = 0; b < aSources.length; b++) {
          var asrc = aSources[b];
          queueItem(asrc.src || asrc.getAttribute('src'), 'audio', asrc.type || '', aTitle, 0, 0, 'audio-source');
        }
      }

      // Picture sources (pick highest width from srcset)
      var pictures = document.querySelectorAll('picture');
      for (var p = 0; p < pictures.length; p++) {
        var pic = pictures[p];
        var picImg = pic.querySelector('img');
        var picTitle = (picImg && (picImg.alt || picImg.title)) || '';
        var pSources = pic.querySelectorAll('source[srcset]');
        for (var ps = 0; ps < pSources.length; ps++) {
          var best = pickBestSrcset(pSources[ps].getAttribute('srcset'));
          if (best) {
            queueItem(best.url, 'image', pSources[ps].type || '', picTitle, best.width, 0, 'picture');
          }
        }
      }

      // Images (skip tiny icons/avatars)
      var imgs = document.querySelectorAll('img');
      for (var k = 0; k < imgs.length; k++) {
        var img = imgs[k];
        var iw = img.naturalWidth || img.width || 0;
        var ih = img.naturalHeight || img.height || 0;
        if (iw > 0 && ih > 0 && iw < MIN_IMG_DIM && ih < MIN_IMG_DIM) continue;
        var iTitle = img.alt || img.title || '';
        var bestSet = pickBestSrcset(img.getAttribute('srcset'));
        if (bestSet) {
          queueItem(bestSet.url, 'image', '', iTitle, bestSet.width || iw, ih, 'img-srcset');
        } else {
          var imgUrl = img.currentSrc || img.src || img.getAttribute('data-src') || img.getAttribute('data-original');
          if (imgUrl && (iw >= MIN_IMG_DIM || ih >= MIN_IMG_DIM || (iw === 0 && ih === 0 && IMAGE_EXT_RE.test(imgUrl)))) {
            queueItem(imgUrl, 'image', '', iTitle, iw, ih, 'img');
          }
        }
      }

      // Large CSS background images
      var bgCandidates = document.querySelectorAll('div, section, figure, article, header, main');
      var bgLimit = Math.min(bgCandidates.length, 250);
      for (var g = 0; g < bgLimit; g++) {
        var el = bgCandidates[g];
        var rect = el.getBoundingClientRect();
        if (rect.width < MIN_BG_DIM || rect.height < MIN_BG_DIM) continue;
        var bg = window.getComputedStyle(el).backgroundImage;
        if (!bg || bg === 'none' || bg.indexOf('url(') === -1) continue;
        var m = bg.match(/url\(["']?([^"')]+)["']?\)/i);
        if (m && m[1]) {
          queueItem(m[1], 'image', '', document.title, Math.round(rect.width), Math.round(rect.height), 'css-bg');
        }
      }
    } catch (_) {}
  }

  function scheduleScan() {
    if (scanTimer) clearTimeout(scanTimer);
    scanTimer = setTimeout(scanDom, DEBOUNCE_MS);
  }

  // Hook fetch() safely
  try {
    if (typeof window.fetch === 'function') {
      var origFetch = window.fetch;
      window.fetch = function () {
        var args = arguments;
        var reqUrl = '';
        try {
          reqUrl = typeof args[0] === 'string' ? args[0] : (args[0] && args[0].url) || '';
        } catch (_) {}
        return origFetch.apply(this, args).then(function (resp) {
          try {
            var finalUrl = (resp && resp.url) || reqUrl;
            var ct = (resp && resp.headers && resp.headers.get('content-type')) || '';
            if (finalUrl && (MEDIA_EXT_RE.test(finalUrl) || /^(video|audio|image)\//i.test(ct) || /mpegurl|dash\+xml/i.test(ct))) {
              queueItem(finalUrl, '', ct, '', 0, 0, 'fetch');
            }
          } catch (_) {}
          return resp;
        });
      };
    }
  } catch (_) {}

  // Hook XMLHttpRequest safely
  try {
    var origOpen = XMLHttpRequest.prototype.open;
    var origSend = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open = function (method, url) {
      try {
        this.__pawdlUrl = typeof url === 'string' ? url : '';
      } catch (_) {}
      return origOpen.apply(this, arguments);
    };
    XMLHttpRequest.prototype.send = function () {
      try {
        var xhr = this;
        xhr.addEventListener('load', function () {
          try {
            var finalUrl = xhr.responseURL || xhr.__pawdlUrl || '';
            var ct = xhr.getResponseHeader('content-type') || '';
            if (finalUrl && (MEDIA_EXT_RE.test(finalUrl) || /^(video|audio|image)\//i.test(ct) || /mpegurl|dash\+xml/i.test(ct))) {
              queueItem(finalUrl, '', ct, '', 0, 0, 'xhr');
            }
          } catch (_) {}
        }, { once: true });
      } catch (_) {}
      return origSend.apply(this, arguments);
    };
  } catch (_) {}

  // Observe dynamic DOM mutations (debounced)
  try {
    var observer = new MutationObserver(scheduleScan);
    if (document.documentElement) {
      observer.observe(document.documentElement, {
        childList: true,
        subtree: true,
        attributes: true,
        attributeFilter: ['src', 'srcset', 'data-src', 'poster', 'style']
      });
    }
  } catch (_) {}

  // Initial scan
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', scheduleScan, { once: true });
  } else {
    scanDom();
  }
  window.addEventListener('load', scheduleScan, { once: true });
})();
