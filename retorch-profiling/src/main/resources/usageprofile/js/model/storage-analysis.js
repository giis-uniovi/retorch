/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
const StorageAnalysis = (() => {
  const total = (list, key) => list.reduce((s, c) => s + c[key], 0);

  const tjobStorage = (list) => {
    const images = new Map();
    let anonymous = 0;
    for (const c of list) {
      if (!c.image) { anonymous += c.imageGb; continue; }
      images.set(c.image, images.has(c.image) ? Math.max(images.get(c.image), c.imageGb) : c.imageGb);
    }
    return total(list, 'layerGb') + total(list, 'volumeGb') + anonymous +
      [...images.values()].reduce((s, v) => s + v, 0);
  };

  const containerTotals = (list) => ({peakCpu: total(list, 'peakCpu'), peakMemGb: total(list, 'peakMemGb'), storageGb: tjobStorage(list)});
  return {tjobStorage, containerTotals};
})();
