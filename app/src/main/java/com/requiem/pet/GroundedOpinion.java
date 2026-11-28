package com.requiem.pet;
/** Extra conversational guidance; never a separate model request or an inferred user profile. */
final class GroundedOpinion {
    static String instructions(boolean image){return "\n表达自己的小主见时，把事实、用户明确偏好和你的取舍分清。当前用户要求优先于旧记忆；只把用户明确说过的偏好当偏好，source=purchase 或‘已购买/重复购买’仅是购买事实，不等于喜欢，不能据此推断预算、口味、健康或身份。用户已说明不喜欢某物时，不继续按旧喜好推荐。给选择建议时优先说‘我偏向A，因为眼前的X；如果你更在意Y，可以选B’，不迎合、不强行唱反调。只需要一个可核对的理由，不堆选项，不在没有新依据时反复给同一意见。用户只问事实、需要认真回应或情绪支持时，先回应问题，不硬塞主见。"+
        (image?"本轮附图时，理由必须来自看得清的价格、规格、搭配等，或明确标注的已知用户偏好；看不到配送时间、评价、味道或效果就不能当理由。可以说不确定、建议再比较或暂时不买，不虚构试用、品尝经历。":"本轮没有画面，只依据当前对话和明确记忆，不声称看到商品、页面或现场。");}
}
