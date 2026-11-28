package com.requiem.pet;

/** A microphone session may deliver repeated callbacks; commit at most one nonempty message. */
final class VoiceSubmission {
    private boolean committed,canceled;
    String accept(String raw){
        String text=VoiceText.draft(raw);
        if(committed||canceled||text.isEmpty())return "";
        committed=true;return text;
    }
    void cancel(){canceled=true;}
}
