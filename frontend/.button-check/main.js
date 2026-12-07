import {createApp,defineComponent,h,ref} from 'vue';
import {Button} from 'ant-design-vue';
import 'ant-design-vue/dist/reset.css';
import Header from '../src/views/case/management/components/CaseLifecycleHeader.vue';
import Panel from '../src/views/case/management/components/CaseContractPanel.vue';
import Opinion from '../src/views/case/management/components/CaseOpinionSection.vue';
import Closure from '../src/views/case/management/components/CaseClosurePanel.vue';
import Related from '../src/views/case/management/components/CaseRelatedTable.vue';
const file=(type)=>({id:type,fileId:type,fileName:type==='formal'?'正式合同.pdf':'预审合同.docx',contractType:type,contractStatus:'pending',contractVersion:1});
createApp(defineComponent({setup(){const disabled=ref(false);const empty=ref(false);return()=>h('main',{style:'padding:24px;display:grid;gap:16px;--primary:212 100% 45%;--background:0 0% 100%;--border:220 13% 91%;--muted-foreground:220 9% 46%'},[
 h(Header,{record:{caseTitle:'案件操作样式验证',caseType:'civil',caseStatus:'contract_pending',caseNo:'测试'},lifecycle:{currentStage:'contract',stages:[],actions:[]},loading:false,busy:false},{actions:()=>[h(Button,{type:'primary'},()=> '合同审核通过'),h(Button,{type:'primary',danger:true},()=> '合同审核退回')]}),
 h(Panel,{detail:{caseId:'fixture',revision:1,preliminaryContracts:empty.value?[]:[file('preliminary')],formalContracts:empty.value?[]:[file('formal')],canUploadPreliminary:true,canUploadFormal:true,canSubmit:true,canApprove:true,canReject:true},disabled:disabled.value,loading:false}),
 h(Opinion,{id:'risk',caseId:'fixture',revision:1,title:'风控意见',opinionType:'risk',canEdit:true,loading:disabled.value}),
 h(Opinion,{id:'finance',caseId:'fixture',revision:1,title:'财务意见',opinionType:'finance',canEdit:true,opinion:{opinion:'测试意见',name:'测试主管',time:'2026-12-04'},loading:disabled.value}),
 h(Closure,{files:empty.value?[]:[{fileId:'file',relationId:'relation',fileName:'结案材料.pdf'}],loading:disabled.value,failed:false}),
 h(Related,{id:'error',title:'失败重试',rows:[],error:'测试加载失败'}),
 h(Button,{onClick:()=>{disabled.value=!disabled.value;}},()=> '切换禁用状态'),h(Button,{onClick:()=>{empty.value=!empty.value;}},()=> '切换空状态'),
]);}})).mount('#app');
