"""Generate an image with Google's Nano Banana 3 through the Gemini API.

Usage:
    python nanobanana.py PROMPT_FILE OUTPUT.png [--aspect 2:3] [--size 2K] [--model gemini-nano-banana-3]

Reads the API key from the GEMINI_API_KEY environment variable
(falls back to the value saved with `setx` in HKCU\\Environment on Windows).
"""
import argparse, base64, json, os, sys, urllib.error, urllib.request

API = "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"


def get_key():
    key = os.environ.get("GEMINI_API_KEY")
    if key:
        return key
    if sys.platform == "win32":
        import winreg
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, "Environment") as k:
            return winreg.QueryValueEx(k, "GEMINI_API_KEY")[0]
    sys.exit("GEMINI_API_KEY is not set")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("prompt_file")
    ap.add_argument("output")
    ap.add_argument("--aspect", default="2:3")
    ap.add_argument("--size", default="2K")
    ap.add_argument("--model", default="gemini-nano-banana-3")
    a = ap.parse_args()

    with open(a.prompt_file, encoding="utf-8") as f:
        prompt = f.read().strip()

    body = {
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {
            "responseModalities": ["TEXT", "IMAGE"],
            "imageConfig": {"aspectRatio": a.aspect, "imageSize": a.size},
        },
    }
    req = urllib.request.Request(
        API.format(model=a.model),
        data=json.dumps(body).encode(),
        headers={"x-goog-api-key": get_key(), "Content-Type": "application/json"},
    )
    try:
        resp = json.load(urllib.request.urlopen(req, timeout=300))
    except urllib.error.HTTPError as e:
        sys.exit(f"HTTP {e.code}: {e.read().decode()[:1500]}")

    saved = False
    for cand in resp.get("candidates", []):
        for part in cand.get("content", {}).get("parts", []):
            if "inlineData" in part and not saved:
                with open(a.output, "wb") as f:
                    f.write(base64.b64decode(part["inlineData"]["data"]))
                saved = True
            elif part.get("text"):
                print("model text:", part["text"][:500])
    if not saved:
        sys.exit("No image returned: " + json.dumps(resp)[:1500])
    print("saved", a.output, "| usage:", resp.get("usageMetadata"))


if __name__ == "__main__":
    main()
