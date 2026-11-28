package com.requiem.pet;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Tracks the prefix of one streamed reply already handed to the speech worker. */
final class ChatReplySpeech {
    private final Supplier<VoiceAssistant> visibleSpeaker;
    private OfflineChatSpeech job;
    private VoiceAssistant owner;
    private String submitted = "";
    private BooleanSupplier bubbleOwnsSpeech;

    ChatReplySpeech(Supplier<VoiceAssistant> visibleSpeaker) {
        this.visibleSpeaker = visibleSpeaker;
    }

    AiController.Listener listener(AiController.Listener completion) {
        return new AiController.Listener() {
            @Override public void complete(String reply,String error){completion.complete(reply,error);}
            @Override public void speechProgress(String partial){progress(partial);}
            @Override public void cancelSpeech(){cancel();}
        };
    }

    void progress(String partial) {
        if (partial.isEmpty()) {
            reset();
            return;
        }
        if (!partial.startsWith(submitted)) {
            reset();
            return;
        }
        int end = VoiceText.stableSpeechEnd(partial, submitted.length());
        if (end <= submitted.length()) return;
        VoiceAssistant speaker = speaker();
        if (speaker == null) {
            cancel();
            return;
        }
        String next = VoiceText.spoken(partial.substring(submitted.length(), end));
        if (next.isEmpty()) return;
        if (job == null) {
            job = speaker.startStreamingReply(next);
            if(job != null) owner=speaker;
        }
        else job.append(next);
        if (job != null) submitted = partial.substring(0, end);
    }

    /** Returns true if the existing job owns this reply or has already been stopped. */
    boolean finish(String reply, String error) {
        if (job == null) return false;
        if (!error.isEmpty() || reply.isEmpty() || speaker() == null) {
            cancel();
            return true;
        }
        if (!reply.startsWith(submitted)) {
            reset();
            return false;
        }
        int end = VoiceText.speechLimit(reply);
        if (submitted.length() < end) {
            job.append(VoiceText.spoken(reply.substring(submitted.length(), end)));
        }
        job.finishInput();
        return true;
    }

    String submittedBy(VoiceAssistant speaker) {
        return owner != null && owner == speaker ? submitted : "";
    }

    void continueInBubble(BooleanSupplier ownsSpeech) {
        bubbleOwnsSpeech = ownsSpeech;
    }

    boolean continuedInBubble() { return bubbleOwnsSpeech != null; }

    private VoiceAssistant speaker() {
        if (bubbleOwnsSpeech == null) return visibleSpeaker.get();
        return bubbleOwnsSpeech.getAsBoolean() ? owner : null;
    }

    void cancel() {
        if (job != null) {
            job.cancel();
            owner.stopStreamingReply(job);
        }
    }

    private void reset() {
        cancel();
        job = null;
        owner = null;
        submitted = "";
    }
}
