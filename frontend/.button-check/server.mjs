import {createServer} from 'vite';
import vue from '@vitejs/plugin-vue';
import vueJsx from '@vitejs/plugin-vue-jsx';
import path from 'node:path';
const root=path.resolve(import.meta.dirname,'..');
const server=await createServer({configFile:false,root,plugins:[vue(),vueJsx()],resolve:{alias:[{find:'#/api/case/management',replacement:path.join(import.meta.dirname,'api.js')},{find:'#/api/case/contract',replacement:path.join(import.meta.dirname,'api.js')},{find:'#',replacement:path.join(root,'src')}]},server:{host:'127.0.0.1',port:5175,strictPort:true},logLevel:'error'});
await server.listen();console.log('Button fixture ready');
