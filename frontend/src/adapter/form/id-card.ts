const idCardWeights = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2];
const idCardChecks = '10X98765432';

function idCardCheckCharacter(first17: string) {
  const checksum = [...first17].reduce(
    (sum, digit, index) => sum + Number(digit) * idCardWeights[index]!,
    0,
  );
  return idCardChecks[checksum % 11];
}

/** 校验居民身份证号码的出生日期及校验位，同时兼容旧版15位号码。 */
export function isValidIdCard(value: string) {
  const normalized = value.trim().toUpperCase();
  const idCard = /^\d{15}$/.test(normalized)
    ? (() => {
        const first17 = `${normalized.slice(0, 6)}19${normalized.slice(6)}`;
        return `${first17}${idCardCheckCharacter(first17)}`;
      })()
    : normalized;
  if (!/^\d{17}[\dX]$/.test(idCard)) return false;

  if (!/^(?:1[1-5]|2[1-3]|3[1-7]|4[1-6]|5[0-4]|6[1-5]|71|8[12]|91)/.test(idCard)) return false;
  const year = Number(idCard.slice(6, 10));
  const month = Number(idCard.slice(10, 12));
  const day = Number(idCard.slice(12, 14));
  const birthDate = new Date(year, month - 1, day);
  if (birthDate > new Date()) return false;
  if (
    birthDate.getFullYear() !== year ||
    birthDate.getMonth() !== month - 1 ||
    birthDate.getDate() !== day
  ) {
    return false;
  }

  return idCard[17] === idCardCheckCharacter(idCard.slice(0, 17));
}
