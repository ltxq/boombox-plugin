package com.hana.boombox.audio.resolvers;

import com.sedmelluq.discord.lavaplayer.container.mpeg.MpegAacTrackConsumer;
import com.sedmelluq.discord.lavaplayer.container.mpeg.MpegFileLoader;
import com.sedmelluq.discord.lavaplayer.container.mpeg.MpegTrackInfo;
import com.sedmelluq.discord.lavaplayer.container.mpeg.reader.MpegFileTrackProvider;
import com.sedmelluq.discord.lavaplayer.source.soundcloud.SoundCloudSegmentDecoder;
import com.sedmelluq.discord.lavaplayer.tools.io.NonSeekableInputStream;
import com.sedmelluq.discord.lavaplayer.tools.io.SeekableInputStream;
import com.sedmelluq.discord.lavaplayer.track.playback.AudioProcessingContext;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.util.function.Supplier;

/**
 * SoundCloud segment decoder for modern AAC HLS streams (fragmented MP4 / fMP4).
 * 
 * SoundCloud's modern HLS streams use audio/mp4 (AAC) format with fMP4 segments (.m4s).
 * The initialization box (ftyp + moov) is located in init.mp4 specified by #EXT-X-MAP:URI.
 * Prepending the init.mp4 bytes before the chained .m4s segments produces a standard,
 * continuously decodable fragmented MP4 stream parsed by Lavaplayer's MpegFileLoader.
 */
public class SoundCloudAacSegmentDecoder implements SoundCloudSegmentDecoder {

    private final Supplier<SeekableInputStream> nextStreamProvider;
    private final byte[] initBytes;

    public SoundCloudAacSegmentDecoder(Supplier<SeekableInputStream> nextStreamProvider, byte[] initBytes) {
        this.nextStreamProvider = nextStreamProvider;
        this.initBytes = initBytes;
    }

    @Override
    public void prepareStream(boolean first) throws IOException {
        // Preparation is handled per stream in playStream
    }

    @Override
    public void resetStream() throws IOException {
        // Stream reset handled per segment by SoundCloudM3uAudioTrack
    }

    @Override
    public void playStream(AudioProcessingContext context, long startPosition, long endPosition)
            throws InterruptedException, IOException {

        try (SeekableInputStream rawStream = nextStreamProvider.get()) {
            if (rawStream == null) {
                return;
            }

            // Prepend init.mp4 (ftyp + moov boxes) if available so MpegFileLoader can parse track metadata
            InputStream combined;
            if (initBytes != null && initBytes.length > 0) {
                combined = new SequenceInputStream(new ByteArrayInputStream(initBytes), rawStream);
            } else {
                combined = rawStream;
            }

            SeekableInputStream seekable = new NonSeekableInputStream(combined);
            MpegFileLoader loader = new MpegFileLoader(seekable);
            loader.parseHeaders();

            // Locate the audio track
            MpegTrackInfo audioTrack = null;
            for (MpegTrackInfo track : loader.getTrackList()) {
                if ("soun".equals(track.handler)) {
                    audioTrack = track;
                    break;
                }
            }

            if (audioTrack == null) {
                throw new IOException("No audio track found in SoundCloud AAC stream");
            }

            // Decode frames and push to Lavaplayer's AudioProcessingContext
            MpegAacTrackConsumer consumer = new MpegAacTrackConsumer(context, audioTrack);
            try {
                consumer.initialise();
                MpegFileTrackProvider trackProvider = loader.loadReader(consumer);
                if (trackProvider != null) {
                    trackProvider.provideFrames();
                }
            } finally {
                consumer.close();
            }
        }
    }

    @Override
    public void close() throws Exception {
        // Resources closed in playStream
    }
}
