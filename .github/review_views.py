"""Render the review sheet in the workflow log as numbered, joinable JPEG chunks."""
import base64
from pathlib import Path

directory = Path('build/review')
assert len(list(directory.glob('*.png'))) >= 11
encoded = base64.b64encode((directory / 'views.jpg').read_bytes()).decode('ascii')
for i in range(0, len(encoded), 2400):
    print('REVIEW_FRAME ' + encoded[i:i+2400])
