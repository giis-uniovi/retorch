/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Facade for the simulator form, results and chart. */
const SimulatorView = (function () {
  function mount(rootEl) { SimulatorForm.mount(rootEl); SimulatorResults.mount(rootEl); }
  function render(vm) {
    SimulatorForm.sync(vm);
    SimulatorResults.render(vm);
    SimulatorChart.render(vm);
  }
  return {mount: mount, read: SimulatorForm.read, render: render, summary: SimulatorResults.summary, resize: SimulatorChart.resize};
})();
