package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class IdPhotoEvidenceTest {
 @Test public void frontNeedsMultipleFields(){assertTrue(IdPhotoEvidence.likely("姓名 示例\n性别 示例\n民族 示例\n公民身份号码"));}
 @Test public void spacingAndBack(){assertTrue(IdPhotoEvidence.likely("中 华 人 民 共 和 国\n居 民 身 份 证\n签 发 机 关\n有 效 期 限"));}
 @Test public void ordinaryCardIsNotId(){assertFalse(IdPhotoEvidence.likely("银行卡 姓名 有效期限"));assertFalse(IdPhotoEvidence.likely("工作证 姓名 性别 出生 住址"));}
 @Test public void mentioningIdOrNumbersAloneIsNotEnough(){assertFalse(IdPhotoEvidence.likely("请携带居民身份证办理业务"));assertFalse(IdPhotoEvidence.likely("公民身份号码 姓名"));assertFalse(IdPhotoEvidence.likely("123456789012345678"));}
 @Test public void handlesNoText(){assertFalse(IdPhotoEvidence.likely(null));assertFalse(IdPhotoEvidence.likely(""));}
}
