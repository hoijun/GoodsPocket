"""Convert the project's monochrome, path-only SVGs to Compose vector drawables."""
from pathlib import Path
from xml.etree import ElementTree as ET

root = Path(__file__).resolve().parents[1]
drawable = root / "composeApp/src/commonMain/composeResources/drawable"
namespace = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", namespace)


def attributes(**values):
    return {f"{{{namespace}}}{name}": value for name, value in values.items()}


for source in sorted((root / "design/icons").glob("*.svg")):
    svg = ET.parse(source).getroot()
    assert svg.attrib["viewBox"] == "0 0 24 24"
    vector = ET.Element("vector", attributes(width="24dp", height="24dp",
                                             viewportWidth="24", viewportHeight="24"))
    for path in svg:
        assert path.tag == "{http://www.w3.org/2000/svg}path"
        props = dict(pathData=path.attrib["d"])
        if path.get("fill") == "none":
            props.update(strokeColor="#FF000000", strokeWidth=path.attrib["stroke-width"],
                         strokeLineCap="round", strokeLineJoin="round")
        else:
            props.update(fillColor="#FF000000", fillType="evenOdd")
        ET.SubElement(vector, "path", attributes(**props))
    ET.indent(vector)
    (drawable / f"ic_{source.stem}.xml").write_text(ET.tostring(vector, encoding="unicode") + "\n")
    if source.stem == "bell":
        # Android small notifications use a monochrome copy of the approved app bell.
        notification = ET.fromstring(ET.tostring(vector, encoding="unicode"))
        for path in notification:
            for color in ("fillColor", "strokeColor"):
                if path.get(f"{{{namespace}}}{color}"):
                    path.set(f"{{{namespace}}}{color}", "#FFFFFFFF")
        native = root / "composeApp/src/androidMain/res/drawable/ic_notification.xml"
        native.write_text(ET.tostring(notification, encoding="unicode") + "\n")
