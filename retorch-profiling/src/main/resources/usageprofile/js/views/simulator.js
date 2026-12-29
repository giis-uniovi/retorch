/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* Facade for the simulator form, results and chart. */
const SimulatorView = (() => {
  const mount = (rootEl) => { SimulatorForm.mount(rootEl); SimulatorResults.mount(rootEl); };
  const render = (vm) => {
    SimulatorForm.sync(vm);
    SimulatorResults.render(vm);
    SimulatorChart.render(vm);
  };
  return {mount, read: SimulatorForm.read, check: SimulatorForm.check, render, summary: SimulatorResults.summary};
})();
