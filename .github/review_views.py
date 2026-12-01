"""Render the review sheet in the workflow log as numbered, joinable JPEG chunks."""
import base64
from pathlib import Path

directory = Path('build/review')
assert len(list(directory.glob('*.png'))) >= 11
encoded = base64.b64encode((directory / 'views.jpg').read_bytes()).decode('ascii')
for i in range(0, len(encoded), 2400):
    print('REVIEW_FRAME ' + encoded[i:i+2400])

# Sample the distributed encodes at the same instants to compare the flybys at both cadences.
import json
import subprocess
for shot, seconds in (("missile",2.0),("drone",1.8),("atomic",3.4)):
    for fps in (30,60):
        movie = directory / "clips" / f"{shot}-{fps}.mp4"
        stream = json.loads(subprocess.check_output(["ffprobe","-v","error","-select_streams","v:0",
            "-show_entries","stream=nb_frames,avg_frame_rate","-of","json",str(movie)]))["streams"][0]
        assert int(stream["nb_frames"]) == round(seconds*fps) and stream["avg_frame_rate"] == f"{fps}/1"
        indices = [round(t*seconds*fps) for t in (.26,.34,.45,.63,.87)]
        select = "+".join(f"eq(n\\,{n})" for n in indices)
        strip = subprocess.check_output(["ffmpeg","-v","error","-i",str(movie),"-vf",
            f"select={select},scale=256:144,tile=5x1","-frames:v","1","-f","image2pipe","-c:v","mjpeg","pipe:1"])
        payload = base64.b64encode(strip).decode()
        for i in range(0,len(payload),2400):
            print(f"FLIGHT_{shot}_{fps} "+payload[i:i+2400])
