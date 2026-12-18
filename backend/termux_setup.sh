#!/data/data/com.termux/files/usr/bin/bash
set -e
pkg update -y
pkg install -y python ffmpeg
python -m pip install --upgrade pip
pip install -r backend/requirements.txt
echo 'Backend ready. Start with: python backend/server.py'
