/*
 * Copyright 2022 The Android Open Source Project
 * Modified for DoorGlance in 2026: support RFC 7587 RTP without Ogg headers.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package androidx.media3.exoplayer.rtsp.reader;

import androidx.media3.common.C;
import androidx.media3.common.util.ParsableByteArray;
import androidx.media3.exoplayer.rtsp.RtpPayloadFormat;
import androidx.media3.extractor.ExtractorOutput;
import androidx.media3.extractor.OpusUtil;
import androidx.media3.extractor.TrackOutput;

/** RTP Opus reader. RFC 7587 payloads contain audio packets, not mandatory Ogg headers. */
final class RtpOpusReader implements RtpPayloadReader {
    private static final int CLOCK_RATE=48_000;
    private final RtpPayloadFormat payloadFormat;
    private TrackOutput output;
    private long firstTimestamp=C.INDEX_UNSET;
    private long offsetUs;
    private boolean audioStarted;

    public RtpOpusReader(RtpPayloadFormat payloadFormat){this.payloadFormat=payloadFormat;}

    @Override public void createTracks(ExtractorOutput extractorOutput,int trackId){
        output=extractorOutput.track(trackId,C.TRACK_TYPE_AUDIO);
        byte[] header=OpusRtpHeaders.synthesize(payloadFormat.format.channelCount);
        setFormat(header);
    }

    private void setFormat(byte[] header){
        output.format(payloadFormat.format.buildUpon()
            .setSampleRate(CLOCK_RATE)
            .setChannelCount(header[9]&255)
            .setInitializationData(OpusUtil.buildInitializationData(header))
            .build());
    }

    @Override public void onReceivingFirstPacket(long timestamp,int sequenceNumber){
        firstTimestamp=timestamp;
    }

    @Override public void consume(ParsableByteArray data,long timestamp,int sequenceNumber,boolean rtpMarker){
        final int size=data.bytesLeft(),position=data.getPosition();
        switch(OpusRtpHeaders.classify(data.getData(),position,size,audioStarted)){
            case ID:
                setFormat(OpusRtpHeaders.copyHead(data.getData(),position));
                return;
            case COMMENT:
            case INVALID_ID:
            case EMPTY:
                return;
            case SAMPLE:
                break;
        }
        // Every ordinary RTP packet is directly decodable. Do not discard the first packet.
        audioStarted=true;
        if(firstTimestamp==C.INDEX_UNSET)firstTimestamp=timestamp;
        output.sampleData(data,size);
        long timeUs=RtpReaderUtils.toSampleTimeUs(offsetUs,timestamp,firstTimestamp,CLOCK_RATE);
        output.sampleMetadata(timeUs,C.BUFFER_FLAG_KEY_FRAME,size,0,null);
    }

    @Override public void seek(long nextRtpTimestamp,long timeUs){
        firstTimestamp=nextRtpTimestamp;
        offsetUs=timeUs;
    }
}
