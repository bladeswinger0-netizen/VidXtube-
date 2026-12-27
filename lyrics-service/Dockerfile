FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1
ENV SWARLYX_LYRICS_DB=/data/swarlyx_lyrics.sqlite3
WORKDIR /app
COPY lyrics-service/requirements.txt /app/requirements.txt
RUN pip install --no-cache-dir -r /app/requirements.txt
COPY lyrics-service/main.py /app/main.py
RUN mkdir -p /data
EXPOSE 8000
CMD ["sh", "-c", "uvicorn main:app --host 0.0.0.0 --port ${PORT:-8000}"]
