/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Icons of the cloud providers and of the kinds of alternative (VM, CONTAINER), shown next to the name of the alternative (filters,
   table, charts, titles). The svg texts are embedded by the generator in <script type="application/json" id="icons"> as
   {"providers": {"<provider label>": "<svg>"}, "kinds": {"<kind>": "<svg>"}, "app": "<svg>"}, only for what the report has; this
   script reads that block once. A provider or kind without icon shows none. "app" is the optional logo of the application under
   test (the header shows it as an informative image, with the name of the SUT as its alt); without it the header shows nothing.
   Theme: in the dark theme the dark neutral fills (e.g. the navy of the AWS logo) are replaced by the foreground colour of the
   theme so they stay visible; the other colours are kept. Icons are decorative (the name is always written next to them). */
const Icons = (() => {
  const SIZE = 16; // px, for the images of the charts and the width/height of the <img>
  const DARK_LUMINANCE = 0.2; // below this (and nearly grey) a fill is "dark ink"
  const NEUTRAL_CHROMA = 0.2; // (max - min) / 255 below this is "nearly grey"
  let source = null; // {providers: {name: svg}, kinds: {name: svg}, app: svg or ''}, read once
  let cache = {key: '', uris: {}};

  const sources = () => {
    if (source) { return source; }
    source = {providers: {}, kinds: {}, app: ''};
    try {
      const element = document.getElementById('icons');
      const parsed = element ? JSON.parse(element.textContent) : {};
      for (const group of ['providers', 'kinds']) {
        for (const name of Object.keys(parsed[group] ?? {})) { source[group][name] = String(parsed[group][name]); }
      }
      if (typeof parsed.app === 'string') { source.app = parsed.app.trim(); }
    } catch { /* no icons: the page works without them */ }
    return source;
  };

  const hasIn = (group, name) => Object.hasOwn(sources()[group], name);
  const has = (provider) => hasIn('providers', provider);
  const hasKind = (kind) => hasIn('kinds', kind);

  const channels = (hex) => {
    const h = hex.length === 4 ? `#${Array.from(hex.slice(1), (c) => c + c).join('')}` : hex;
    return [1, 3, 5].map((i) => Number.parseInt(h.slice(i, i + 2), 16) / 255);
  };

  const luminance = (rgb) => {
    const lin = rgb.map((v) => v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055)**2.4);
    return 0.2126 * lin[0] + 0.7152 * lin[1] + 0.0722 * lin[2];
  };

  /* Dark and nearly grey: ink that vanishes on a dark background. */
  const isDarkInk = (hex) => {
    const rgb = channels(hex);
    return luminance(rgb) < DARK_LUMINANCE && Math.max(...rgb) - Math.min(...rgb) < NEUTRAL_CHROMA;
  };

  /* The svg text for the theme in effect. */
  const themedSvg = (svg) => {
    if (Theme.effective() !== 'dark') { return svg; }
    const {fg} = Theme.colors();
    return svg.replace(/fill="(#[0-9a-fA-F]{6}|#[0-9a-fA-F]{3})"/g, (all, hex) => isDarkInk(hex) ? `fill="${fg}"` : all);
  };

  /* Data URI of the svg for the theme in effect, cached by id until the theme or its foreground colour changes. */
  const cachedUri = (id, svg) => {
    const key = Theme.effective() + Theme.colors().fg;
    if (cache.key !== key) { cache = {key, uris: {}}; }
    cache.uris[id] ||= `data:image/svg+xml,${encodeURIComponent(themedSvg(svg))}`;
    return cache.uris[id];
  };

  /* Data URI of the icon, or '' without icon. */
  const uriOf = (group, name) => hasIn(group, name) ? cachedUri(`${group}/${name}`, sources()[group][name]) : '';

  /* The logo of the application under test: present only when the page embeds it. */
  const hasApp = () => sources().app !== '';

  const appUri = () => hasApp() ? cachedUri('app', sources().app) : '';

  /* The logo as a trusted <img> (class app-logo) or nothing. It is informative, not decorative: alt says which application it is. */
  const appImg = (alt) => hasApp() ? Html.t`<img class="app-logo" src="${appUri()}" alt="${alt}">` : Html.raw('');

  const uri = (provider) => uriOf('providers', provider);
  const kindUri = (kind) => uriOf('kinds', kind);

  /* Decorative <img> (trusted fragment) or nothing: the name always goes next to it, so alt is empty. */
  const imgOf = (group, name) => hasIn(group, name) ? Html.t`<img class="prov-icon" src="${uriOf(group, name)}" alt="" width="16" height="16">` : Html.raw('');

  const img = (provider) => imgOf('providers', provider);
  const kindImg = (kind) => imgOf('kinds', kind);

  /* The icons of an alternative: provider and kind. */
  const both = (provider, kind) => Html.t`${imgOf('providers', provider)}${imgOf('kinds', kind)}`;

  /* ECharts axis labels with the icons before the text. providers and kinds: the provider and the kind of every category, in the
     order of the categories (kinds is optional). Returns {rich, formatter}: use rich as axisLabel.rich and formatter as
     axisLabel.formatter (value, index). The image styles are i_<n> (providers) and k_<n> (kinds). */
  const rich = (providers, kinds) => {
    const styles = {};
    const lists = {i: {group: 'providers', names: [], of: providers}, k: {group: 'kinds', names: [], of: kinds || []}};
    for (const prefix of Object.keys(lists)) {
      const l = lists[prefix];
      for (const name of l.of) {
        if (hasIn(l.group, name) && !l.names.includes(name)) {
          l.names.push(name);
          styles[`${prefix}_${l.names.length - 1}`] = {width: SIZE, height: SIZE, backgroundColor: {image: uriOf(l.group, name)}};
        }
      }
    }
    const formatter = (value, index) => {
      let text = '';
      for (const prefix of Object.keys(lists)) {
        const at = lists[prefix].names.indexOf(lists[prefix].of[index]);
        if (at >= 0) { text += `{${prefix}_${at}|} `; }
      }
      return text + value;
    };
    return {rich: styles, formatter};
  };

  return {has, hasKind, hasApp, appUri, appImg, uri, kindUri, img, kindImg, both, rich};
})();
