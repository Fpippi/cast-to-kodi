package it.franc.casttokodi.sites

import it.franc.casttokodi.domainOf
import it.franc.casttokodi.tr

// Addon AnimeUnity: dopo l'invio si accodano da soli gli episodi successivi (#15).
// Il giro (pagina -> player VixCloud -> Kodi) lo fa MainActivity.queueNextEpisodes; qui ciò che dipende dal sito.

// Più di qualche episodio non serve: i link scadono dopo qualche ora
const val MAX_AUTO_NEXT = 3

// Spento finché non lo si accende in ⋮ → Impostazioni (scelta di Pippo, 2026-10-22)
const val DEFAULT_AUTO_NEXT = 0

// Come si legge la scelta nelle Impostazioni
fun autoNextLabel(count: Int): String = when {
    count <= 0 -> tr("Spento", "Off")
    count == 1 -> tr("Accoda da solo l'episodio dopo", "Queues the next episode by itself")
    else -> tr("Accoda da solo i prossimi $count episodi", "Queues the next $count episodes by itself")
}

private val EPISODE_PATH = Regex("/anime/[^/]+/\\d+/?")

// true sulla pagina di un episodio (animeunity.<qualunque>/anime/<titolo>/<id>): solo lì si cercano i successivi
fun isAnimeUnityEpisode(host: String?, path: String?): Boolean =
    domainOf(host).startsWith("animeunity.") && EPISODE_PATH.matches(path.orEmpty())

// Eseguito nella pagina dell'episodio AnimeUnity: rilegge la pagina (stessi cookie, niente Cloudflare), prende
// l'elenco degli episodi dall'elemento <video-player> e, per ognuno dei COUNT successivi, l'embed_url del suo player.
const val NEXT_EPISODES_JS = """(function (n) {
  // Il player: <video-player>, o (2026-12-26: nel diario di Pippo la pagina non lo aveva più) un elemento qualunque
  // con gli stessi attributi, nella pagina riletta o in quella aperta
  function find(doc) {
    return doc.querySelector('video-player') || doc.querySelector('[embed_url][episodes]') ||
      doc.querySelector('[episodes][anime]') || doc.querySelector('[embed_url]');
  }
  function get(url) {
    var x = new XMLHttpRequest();
    x.open('GET', url, false);
    x.send();
    return x;
  }
  function json(url) {
    try { var x = get(url); return x.status == 200 ? JSON.parse(x.responseText) : null; } catch (e) { return null; }
  }
  // Senza player: gli episodi dalle API del sito (/info_api/<serie>/, a blocchi di 120) e il player di un episodio da
  // /embed-url/<id>. Ipotesi presa dagli scraper open source, non verificata sul sito vero
  function apiEpisodes(anime, want) {
    var info = json('/info_api/' + anime + '/');
    var total = info && info.episodes_count;
    if (!total) return null;
    var all = [];
    for (var start = 1; start <= total && start <= 1200; start += 120) {
      var part = json('/info_api/' + anime + '/1?start_range=' + start + '&end_range=' + Math.min(start + 119, total));
      if (!part || !part.episodes) break;
      all = all.concat(part.episodes);
      if (want && all.some(function (e, k) { return String(e.id) == want && k + 1 < all.length; })) break;
    }
    return { count: total, episodes: all };
  }
  function apiEmbed(id) {
    try {
      var x = get('/embed-url/' + id);
      var u = x.status == 200 ? x.responseText.trim() : '';
      return /^https?:\/\//.test(u) ? u : null;
    } catch (e) { return null; }
  }
  function player(url) {
    var x = get(url);
    if (x.status != 200) return null;
    return find(new DOMParser().parseFromString(x.responseText, 'text/html'));
  }
  try {
    var id = location.pathname.replace(/\/$/, '').split('/').pop();
    var p = player(location.href) || find(document);
    var episodes;
    if (p) episodes = JSON.parse(p.getAttribute('episodes') || '[]');
    else {
      var m = location.pathname.match(/\/anime\/(\d+)-/);
      var list = m ? apiEpisodes(m[1], id) : null;
      if (!list) return JSON.stringify({ error: 'player' });
      episodes = list.episodes;
    }
    var i = episodes.findIndex(function (e) { return String(e.id) == id; });
    if (i < 0) return JSON.stringify({ error: 'episode' });
    var base = location.pathname.replace(/\/$/, '').replace(/\/[^\/]*$/, '');
    var next = episodes.slice(i + 1, i + 1 + n).map(function (e) {
      var q = player(location.origin + base + '/' + e.id);
      var embed = q ? q.getAttribute('embed_url') : null;
      return { id: String(e.id), number: String(e.number), embed: embed || apiEmbed(e.id) };
    });
    return JSON.stringify({ next: next });
  } catch (e) {
    return JSON.stringify({ error: String(e) });
  }
})(COUNT)"""

// Nome in coda di un episodio accodato da solo, dal nome della pagina di quello mandato:
// "JoJo Episodio 3" -> "JoJo Episodio 4"; se la pagina non dice il numero, lo si aggiunge. In italiano come il sito
// anche con l'app in inglese: il nome segue quello della pagina (e Watching riconosce sia "Episodio" sia "Episode")
fun nextEpisodeTitle(current: String, number: String): String {
    val episode = Regex("(?i)\\b(episodio|ep\\.?)\\s*\\d+")
    val last = episode.findAll(current).lastOrNull() ?: return "$current · Episodio $number".trimStart(' ', '·') // non tradurre
    return current.replaceRange(last.range, "Episodio $number") // non tradurre
}

private val SERIES_PATH = Regex("(/anime/[^/]+)(?:/\\d+)?/?")

// La serie di una pagina AnimeUnity, con o senza episodio: "/anime/1234-jojo/56789" -> "/anime/1234-jojo".
// Resta uguale quando il sito cambia dominio, quindi è lei a riconoscere la serie (vedi Watching.kt). null fuori da AnimeUnity
fun animeUnitySeries(host: String?, path: String?): String? {
    if (!domainOf(host).startsWith("animeunity.")) return null
    return SERIES_PATH.matchEntire(path.orEmpty())?.groupValues?.get(1)
}

// Nome della serie dall'indirizzo, quando la pagina non lo dice: "/anime/1234-jojo-no-kimyou" -> "Jojo No Kimyou"
fun animeUnitySlugTitle(series: String): String =
    series.substringAfterLast('/').replace(Regex("^\\d+-"), "").split('-').filter { it.isNotBlank() }
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

// Eseguito nella pagina di un episodio AnimeUnity, come NEXT_EPISODES_JS: nome della serie, numero dell'episodio,
// quanti sono, quello dopo (id e numero), il player di questo (embed_url) e la copertina della serie, per "Continua a guardare";
// gli id MyAnimeList/AniList della serie per i tempi di AniSkip.
const val EPISODE_INFO_JS = """(function () {
  function pageImage(html) {
    var m = new DOMParser().parseFromString(html, 'text/html').querySelector('meta[property="og:image"]');
    return m ? m.content : '';
  }
  // Il player: <video-player>, o (2026-12-26: nel diario di Pippo la pagina non lo aveva più) un elemento qualunque
  // con gli stessi attributi, nella pagina riletta o in quella aperta
  function find(doc) {
    return doc.querySelector('video-player') || doc.querySelector('[embed_url][episodes]') ||
      doc.querySelector('[episodes][anime]') || doc.querySelector('[embed_url]');
  }
  function get(url) {
    var x = new XMLHttpRequest();
    x.open('GET', url, false);
    x.send();
    return x;
  }
  function json(url) {
    try { var x = get(url); return x.status == 200 ? JSON.parse(x.responseText) : null; } catch (e) { return null; }
  }
  // Senza player: gli episodi dalle API del sito (/info_api/<serie>/, a blocchi di 120) e il player di un episodio da
  // /embed-url/<id>. Ipotesi presa dagli scraper open source, non verificata sul sito vero
  function apiEpisodes(anime, want) {
    var info = json('/info_api/' + anime + '/');
    var total = info && info.episodes_count;
    if (!total) return null;
    var all = [];
    for (var start = 1; start <= total && start <= 1200; start += 120) {
      var part = json('/info_api/' + anime + '/1?start_range=' + start + '&end_range=' + Math.min(start + 119, total));
      if (!part || !part.episodes) break;
      all = all.concat(part.episodes);
      if (want && all.some(function (e, k) { return String(e.id) == want && k + 1 < all.length; })) break;
    }
    return { count: total, episodes: all };
  }
  function apiEmbed(id) {
    try {
      var x = get('/embed-url/' + id);
      var u = x.status == 200 ? x.responseText.trim() : '';
      return /^https?:\/\//.test(u) ? u : null;
    } catch (e) { return null; }
  }
  // Nessun player nella pagina: quello che si può avere lo stesso, se no l'errore di prima
  function withoutPlayer(html) {
    var m = location.pathname.match(/\/anime\/(\d+)-[^\/]*(?:\/(\d+))?/);
    if (!m || !m[2]) return JSON.stringify({ error: 'player' });
    var list = apiEpisodes(m[1], m[2]);
    var frame = document.querySelector('iframe[src*="/embed/"]');
    var embed = apiEmbed(m[2]) || (frame ? frame.src : '');
    if (!embed) return JSON.stringify({ error: 'player' });
    var episodes = list ? list.episodes : [];
    var i = episodes.findIndex(function (e) { return String(e.id) == m[2]; });
    var next = i >= 0 && i + 1 < episodes.length ? episodes[i + 1] : null;
    var t = document.title || '';
    var n = t.match(/\b(?:episodio|episode|ep\.?)\s*(\d+)/i);
    return JSON.stringify({
      title: t.replace(/\s+(?:episodio|episode|ep\.?)\s*\d+[\s\S]*$/i, '').replace(/\s+streaming[\s\S]*$/i, '').trim(),
      id: m[2],
      number: i >= 0 ? String(episodes[i].number) : (n ? n[1] : ''),
      count: list ? list.count : 0,
      next: next ? { id: String(next.id), number: String(next.number) } : null,
      embed: embed,
      image: pageImage(html),
      mal: '',
      anilist: '',
      first: episodes.length ? String(episodes[0].number) : '',
      via: 'api'
    });
  }
  try {
    var x = get(location.href);
    if (x.status != 200) return JSON.stringify({ error: 'http' });
    var p = find(new DOMParser().parseFromString(x.responseText, 'text/html')) || find(document);
    if (!p) return withoutPlayer(x.responseText);
    var episodes = JSON.parse(p.getAttribute('episodes') || '[]');
    var anime = {};
    try { anime = JSON.parse(p.getAttribute('anime') || '{}'); } catch (e) {}
    var id = location.pathname.replace(/\/$/, '').split('/').pop();
    var i = episodes.findIndex(function (e) { return String(e.id) == id; });
    if (i < 0) {
      // Pagina della serie (/anime/1234-jojo), senza episodio nell'indirizzo: quello che il player ha aperto
      try {
        var current = JSON.parse(p.getAttribute('episode') || 'null');
        if (current) i = episodes.findIndex(function (e) { return String(e.id) == String(current.id); });
      } catch (e) {}
    }
    var next = i >= 0 && i + 1 < episodes.length ? episodes[i + 1] : null;
    return JSON.stringify({
      title: anime.title_eng || anime.title || anime.title_it || '',
      id: i >= 0 ? String(episodes[i].id) : '',
      number: i >= 0 ? String(episodes[i].number) : '',
      count: anime.episodes_count || episodes.length,
      next: next ? { id: String(next.id), number: String(next.number) } : null,
      embed: p.getAttribute('embed_url') || '',
      image: anime.imageurl_cover || anime.cover || anime.imageurl || pageImage(x.responseText),
      // Per AniSkip (#150): la serie su MyAnimeList o AniList (nomi dei campi non verificati sul sito vero) e il numero
      // del primo episodio elencato, per le parti che continuano la numerazione (aniSkipShift)
      mal: String(anime.mal_id || anime.myanimelist_id || ''),
      anilist: String(anime.anilist_id || ''),
      first: episodes.length ? String(episodes[0].number) : ''
    });
  } catch (e) {
    return JSON.stringify({ error: String(e) });
  }
})()"""
