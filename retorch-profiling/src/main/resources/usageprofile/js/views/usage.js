/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
/* View: the measured usage of the execution (CPU, memory and disk over time) with its data table. It shares the time axis (range,
   plot margins and zoom) with the execution graph (see Charts.timeFrame). vm: {timeline: {t, cpu, memGb, diskGb}}. */
const UsageView = (function () {
  function render(vm) { Charts.usage(vm.timeline); }

  return {render: render};
})();
