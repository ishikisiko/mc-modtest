"use strict";

const builds = {
  suanni: require("./suanni.cjs"),
  bronze: require("./bronze.cjs"),
  owl: require("./owl.cjs"),
};

const models = {};
for (const [style, build] of Object.entries(builds)) {
  for (let grade = 1; grade <= 4; grade++) {
    models[style + "_" + grade] = build(grade);
  }
}
process.stdout.write(JSON.stringify(models));
