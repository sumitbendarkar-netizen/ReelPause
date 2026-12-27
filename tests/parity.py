"""Run the Android inference implementation on the same sklearn reference cases."""

from pathlib import Path
from subprocess import run
import json

out = Path("build/parity")
out.mkdir(parents=True, exist_ok=True)
model = json.loads(Path("shared/model.json").read_text())
checks = json.loads(Path("ml/results.json").read_text())["checks"]
java = """package app.reelpause;
class Check {
    public static void main(String[] args) {
"""
for check in checks:
    bins = ",".join(map(str, check["bins"]))
    weights = ",".join(map(str, model["weights"]))
    java += f"if(Math.abs(Forecast.predict(new int[]{{{bins}}}, new double[]{{{weights}}}, {model['bias']}) - {check['score']})>1e-10)throw new AssertionError();\n"
java += "}}"
(out / "Check.java").write_text(java)
run(
    [
        "java",
        "-m",
        "jdk.compiler/com.sun.tools.javac.Main",
        "-d",
        str(out),
        "android/src/app/reelpause/Forecast.java",
        str(out / "Check.java"),
    ],
    check=True,
)
run(["java", "-cp", str(out), "app.reelpause.Check"], check=True)
print("Java and scikit-learn agree on all reference examples.")
