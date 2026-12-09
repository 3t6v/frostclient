package dev.frost.spotify;

/** Anything that can tell us what is playing: the local Spotify app, or the Spotify Web API. */
public interface MusicSource {
    NowPlaying nowPlaying();
    String message();
    void start();
    void stop();
}
