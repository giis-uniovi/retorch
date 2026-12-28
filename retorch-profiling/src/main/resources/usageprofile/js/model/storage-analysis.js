/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const StorageAnalysis = (function () {
  function total(list, key) { return list.reduce(function (s, c) { return s + c[key]; }, 0); }

  function tjobStorage(list) {
    const images = new Map();
    let anonymous = 0;
    list.forEach(function (c) {
      if (!c.image) { anonymous += c.imageGb; return; }
      images.set(c.image, images.has(c.image) ? Math.max(images.get(c.image), c.imageGb) : c.imageGb);
    });
    return total(list, 'layerGb') + total(list, 'volumeGb') + anonymous +
      Array.from(images.values()).reduce(function (s, v) { return s + v; }, 0);
  }

  function containerTotals(list) {
    return {peakCpu: total(list, 'peakCpu'), peakMemGb: total(list, 'peakMemGb'), storageGb: tjobStorage(list)};
  }
  return {total: total, tjobStorage: tjobStorage, containerTotals: containerTotals};
})();
