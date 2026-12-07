import type { CaseLetterContent } from '#/api/case/application';

import dayjs from 'dayjs';

export interface LetterField {
  key: keyof CaseLetterContent;
  label: string;
  type?: 'date' | 'number' | 'stage' | 'agency' | 'textarea';
  required: boolean;
  maxLength?: number;
  placeholder?: string;
}

const field = (key: keyof CaseLetterContent, label: string, extra: Partial<LetterField> = {}): LetterField =>
  ({ key, label, required: true, maxLength: 200, ...extra });
const client = field('clientName', '委托人');
const firm = field('lawFirmName', '律所名称');
const lawyer = field('lawyerName', '律师姓名', { placeholder: '多个律师请用“、”号隔开' });
const cause = field('cause', '案由', { maxLength: 500 });
const date = field('issueDate', '出函日期', { type: 'date' });
const organization = field('recipientOrganization', '收函单位');
const phone = field('lawyerPhone', '律师电话', { required: false, maxLength: 30 });
const defendant = field('defendantName', '被告人/犯罪嫌疑人');
const stage = field('caseStage', '案件阶段', { type: 'stage' });

// 字段配置同时用于内容编辑、申请摘要和审核详情；相同结构只调整标签与差异字段。
const authorization = [client, firm, lawyer, cause];
const official = [organization, client, lawyer, cause];
const meeting = [organization, lawyer, cause, defendant, date, phone];
const letterFields: Record<string, LetterField[]> = {
  '委托书（担任申诉代理人）': [...authorization, field('appellant', '申诉人'), date],
  '委托书（担任辩护人）': [client, firm, lawyer, field('defendantName', '犯罪嫌疑人/被告人'), cause, stage, date],
  '委托书（担任诉讼代理人）': [...authorization, field('agencyItem', '第几项', { type: 'agency', maxLength: 20, placeholder: '请选择或输入第几项' }), field('agencyAuthority', '代理权限', { maxLength: 1000 }), stage, date],
  '律师调查专用介绍信': [organization, lawyer, field('investigationMatter', '调查事项', { maxLength: 1000 }), date, field('validUntil', '有效期', { type: 'date' }), phone],
  '律所介绍信': [organization, lawyer, field('peopleCount', '人数', { type: 'number', maxLength: 10 }), field('specificMatter', '具体事宜', { maxLength: 1000 }), field('validUntil', '有效期', { type: 'date' }), date, phone],
  '重新鉴定、勘验申请书': [organization, lawyer, field('lawyerContact', '律师通讯地址或联系方式', { maxLength: 500 }), cause, field('defendantName', '犯罪嫌疑人/被告人'), field('appraisalMatter', '鉴定、勘验事项', { maxLength: 1000 }), date, field('existingProblem', '存在的问题', { maxLength: 1000 })],
  '会见函': meeting,
  '律师事务所函(刑附民-诉讼代理人)': [...official, field('partyName', '当事人'), date, phone],
  '律师事务所函(法院)': [...official, field('defendantName', '被告人/犯罪嫌疑人/上诉人'), date, phone],
  '接受指定辩护函': meeting,
  '申请会见函(国恐案)': [organization, lawyer, field('meetingLocation', '会见地点', { maxLength: 500 }), cause, field('defendantName', '犯罪嫌疑人'), date, phone],
  '律师事务所函(公安、检察院)': [...official, defendant, date, phone],
  '其他': [field('customContent', '函件内容', { type: 'textarea', maxLength: 2000 })],
};

export const letterStageOptions = [
  { value: 'investigation', label: '侦查' },
  { value: 'prosecution', label: '审查起诉' },
  { value: 'first_instance', label: '一审' },
  { value: 'second_instance', label: '二审' },
  { value: 'protest', label: '抗诉阶段' },
  { value: 'appeal', label: '申诉阶段' },
  { value: 'retrial', label: '再审' },
  { value: 'execution', label: '执行' },
];

export function getLetterFields(letterType: string): LetterField[] {
  return Object.hasOwn(letterFields, letterType) ? letterFields[letterType]! : letterFields['其他']!;
}

export function isCustomLetterType(letterType: string): boolean {
  return letterType === '其他' || !Object.hasOwn(letterFields, letterType);
}

export function createLetterContent(defaults: CaseLetterContent = {}): CaseLetterContent {
  return { ...defaults, issueDate: defaults.issueDate || dayjs().format('YYYY-MM-DD') };
}

export function cleanLetterContent(letterType: string, content: CaseLetterContent): CaseLetterContent {
  return Object.fromEntries(getLetterFields(letterType)
    .map(({ key }) => [key, content[key]?.trim()])
    .filter(([, value]) => Boolean(value)));
}

export function validateLetterContent(letterType: string, content: CaseLetterContent): string | undefined {
  for (const item of getLetterFields(letterType)) {
    const value = content[item.key]?.trim();
    if (item.required && !value) return `请填写${item.label}`;
    if (value && item.maxLength && value.length > item.maxLength) return `${item.label}不能超过${item.maxLength}字`;
    if (value && item.type === 'date' && (!/^[1-9]\d{3}-\d{2}-\d{2}$/.test(value) || dayjs(value).format('YYYY-MM-DD') !== value)) return `请选择有效的${item.label}`;
    if (value && item.type === 'number' && !/^[1-9]\d{0,9}$/.test(value)) return `${item.label}须为不超过10位的正整数`;
    if (value && item.key === 'lawyerPhone' && !/^[+()\d\s-]{6,30}$/.test(value)) return '请输入有效的律师电话';
    if (value && item.type === 'stage' && !letterStageOptions.some((option) => option.value === value)) return '请选择有效的案件阶段';
  }
  if (content.validUntil && content.issueDate && content.validUntil < content.issueDate) return '有效期不能早于出函日期';
  return undefined;
}

export function formatLetterContent(letterType: string, content: CaseLetterContent = {}): Array<{ label: string; value: string }> {
  return getLetterFields(letterType).map(({ key, label, type }) => ({
    label,
    value: type === 'stage' ? letterStageOptions.find((item) => item.value === content[key])?.label ?? content[key] ?? '' : content[key] ?? '',
  })).filter(({ value }) => Boolean(value));
}

export function summarizeLetterContent(letterType: string, content: CaseLetterContent): string {
  return formatLetterContent(letterType, content).map(({ label, value }) => `${label}：${value}`).join('；');
}
