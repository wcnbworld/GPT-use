package com.requiem.pet;

final class LocalCommand {
    enum Kind { TASK, TIMER, PHONE, CHAT }
    static Kind classify(String prompt) {
        if(TaskCommand.matches(prompt))return Kind.TASK;
        if(TimerCommand.matches(prompt))return Kind.TIMER;
        if(PhoneCommand.looksLikeVoiceCommand(prompt))return Kind.PHONE;
        return Kind.CHAT;
    }
}
