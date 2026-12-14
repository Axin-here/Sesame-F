package io.github.daqinshihuang.sesame.model.task.sesameSports;

/**
 * 后台 WebView 用的 AlipayJSBridge 模拟实现。
 *
 * <p>支付宝 H5 页面在 {@code document.readyState==='complete'} 之后会等
 * {@code AlipayJSBridgeReady} 事件, 然后通过 bridge 拿 userId / 系统信息 / mtop 通道,
 * 之后 aplus 才会带 spm、userId 发浏览埋点。裸 WebView 没有这些, 页面就停在第一步,
 * 埋点一条都不发 —— 这正是 2026-12-13 04:36 那轮 11 个任务全部"加载成功、服务端 0 计数"的原因。
 *
 * <p>这里补一个尽可能完整的 mock: 事件系统、约 25 个常用 JSAPI、以及一个会真的往
 * {@code acs.m.taobao.com} 发请求的 mtop 通道。目标是让页面 JS 能跑完初始化流程并自己发埋点,
 * 模块不碰任何签名参数。
 */
final class SesameSportsBridge {

    private SesameSportsBridge() {
    }

    /** 生成注入用的 JS, userId 用于页面自检与埋点身份字段。 */
    static String js(String userId) {
        String uid = userId == null ? "" : userId;
        StringBuilder b = new StringBuilder(8192);
        b.append("(function(){");
        b.append("if(window.__sesameBridgeInstalled)return;");
        b.append("window.__sesameBridgeInstalled=true;");
        // 错误收集: 页面 JS 跑不起来时, 自检里能看到原因
        b.append("window.__sesameErrs=[];");
        b.append("try{");
        b.append("window.addEventListener('error',function(e){");
        b.append("try{window.__sesameErrs.push('E:'+((e&&e.message)||'')+'@'+((e&&e.filename)||'').slice(-36));}catch(x){}");
        b.append("},true);");
        b.append("window.addEventListener('unhandledrejection',function(e){");
        b.append("try{var r=(e&&e.reason)||'';var m=(r&&r.message)||String(r);");
        b.append("var st=(r&&r.stack)?String(r.stack).split('\\\\n')[1]:'';");
        b.append("window.__sesameErrs.push('R:'+String(m).slice(0,70)+(st?('@'+st.slice(0,50)):''));}catch(x){}");
        b.append("});");
        b.append("}catch(x){}");
        b.append("var UID=").append(q(uid)).append(";");
        b.append("var L={};");
        // --- 工具 ---
        b.append("function fire(ev,d){var a=L[ev]||[];for(var i=0;i<a.length;i++){try{a[i](d)}catch(e){}}}");
        b.append("function done(cb,r){if(cb){try{cb(r)}catch(e){}}}");
        b.append("function ok(cb,extra){var r={success:true};if(extra){for(var k in extra)r[k]=extra[k];}done(cb,r);}");
        // 万能空对象: 任何未定义的属性/调用都返回它, 页面永远不会因为 bridge 缺字段抛 undefined
        b.append("function __any(n){");
        b.append("var f=function(){return __any(n+'()')};");
        b.append("f.jsApi={};f.jsApiCacheWhitelist=[];f.length=0;");
        b.append("try{return new Proxy(f,{");
        b.append("get:function(t,k){");
        b.append("if(k in t)return t[k];");
        b.append("if(k==='then')return undefined;");
        b.append("if(k===Symbol.iterator)return function*(){};");
        b.append("if(k==='toString'||k==='toLocaleString'||k==='toJSON')return function(){return ''};");
        b.append("if(k==='valueOf')return function(){return 0};");
        b.append("if(k==='forEach'||k==='map'||k==='filter'||k==='slice'||k==='concat')return function(){return []};");
        b.append("if(k==='includes'||k==='indexOf')return function(){return -1};");
        b.append("if(k==='hasOwnProperty'||k==='isPrototypeOf')return function(){return false};");
        b.append("return __any(n+'.'+String(k));");
        b.append("},");
        b.append("apply:function(){return __any(n+'()')},");
        b.append("construct:function(){return __any('new '+n)},");
        b.append("has:function(){return true}");
        b.append("})}catch(e){return f}");
        b.append("}");
        b.append("var SYS={success:true,platform:'Android',system:'Android 16',version:'12.12.50.8000',"
                + "appVersion:'12.12.50.8000',appName:'alipay',brand:'Xiaomi',model:'socrates',"
                + "screenWidth:1080,screenHeight:2400,pixelRatio:3,language:'zh-Hans',locale:'zh-Hans-CN',"
                + "titleBarHeight:48,statusBarHeight:72,toolbarMenu:false,container:'Nebula',"
                + "clientVersion:'12.12.50.8000',userId:UID,uid:UID};");
        // --- API 表 ---
        b.append("var API={};");
        b.append("API.ready=function(p,cb){setTimeout(function(){ok(cb)},0)};");
        b.append("API.getSystemInfo=function(p,cb){done(cb,SYS)};");
        b.append("API.getSystemInfoSync=function(){return SYS};");
        b.append("API.getClientInfo=function(p,cb){done(cb,SYS)};");
        b.append("API.getUserInfo=function(p,cb){ok(cb,{userId:UID,uid:UID,loginId:UID,userName:UID,avatar:''})};");
        b.append("API.getUserId=function(p,cb){ok(cb,{userId:UID,uid:UID})};");
        b.append("API.getAuthCode=function(p,cb){done(cb,{success:false,error:1,errorMessage:'mock-no-authcode'})};");
        b.append("API.getNetworkType=function(p,cb){ok(cb,{networkType:'wifi'})};");
        b.append("API.getStartupParams=function(p,cb){ok(cb,{url:location.href,appId:'',page:'',query:{}})};");
        b.append("API.toast=function(p,cb){ok(cb)};");
        b.append("API.alert=function(p,cb){ok(cb)};");
        b.append("API.confirm=function(p,cb){ok(cb,{ok:true,buttonIndex:1})};");
        b.append("API.setTitle=function(p,cb){try{if(p&&p.title!=null){document.title=String(p.title)}}catch(e){}ok(cb)};");
        b.append("API.setBar=function(p,cb){ok(cb)};");
        b.append("API.setOptionMenu=function(p,cb){ok(cb)};");
        b.append("API.showOptionMenu=function(p,cb){ok(cb)};");
        b.append("API.hideOptionMenu=function(p,cb){ok(cb)};");
        b.append("API.showLoading=function(p,cb){ok(cb)};");
        b.append("API.hideLoading=function(p,cb){ok(cb)};");
        b.append("API.exitApp=function(p,cb){ok(cb)};");
        b.append("API.pushWindow=function(p,cb){ok(cb)};");
        b.append("API.popWindow=function(p,cb){ok(cb)};");
        b.append("API.closeWindow=function(p,cb){ok(cb)};");
        b.append("API.startApp=function(p,cb){done(cb,{success:false,error:1,errorMessage:'mock-block-startApp'})};");
        b.append("API.scan=function(p,cb){done(cb,{success:false,error:1,errorMessage:'mock-no-scan'})};");
        b.append("API.share=function(p,cb){done(cb,{success:false,error:1,errorMessage:'mock-no-share'})};");
        b.append("API.tradePay=function(p,cb){done(cb,{success:false,error:1,errorMessage:'mock-no-trade'})};");
        b.append("API.setSessionData=function(p,cb){ok(cb)};");
        b.append("API.getSessionData=function(p,cb){ok(cb,{data:{}})};");
        b.append("API.postNotification=function(p,cb){try{fire((p&&p.name)||'',(p&&p.data)||{})}catch(e){}ok(cb)};");
        b.append("API.onMessage=function(p,cb){L['message']=(L['message']||[]).concat([cb])};");
        b.append("API.registerHandler=function(p,cb){window.__sesameHandlers=window.__sesameHandlers||{};"
                + "if(p&&p.handlerName)window.__sesameHandlers[p.handlerName]=cb;ok(cb)};");
        b.append("API.unregisterHandler=function(p,cb){try{if(p&&window.__sesameHandlers)delete window.__sesameHandlers[p.handlerName]}catch(e){}ok(cb)};");
        b.append("API.setupWebViewJavascriptBridge=function(p,cb){ok(cb)};");
        // --- mtop: 优先走 native 签名通道, 失败退回裸 XHR ---
        b.append("API.mtop=function(p,cb){");
        b.append("try{");
        b.append("var api=(p&&(p.api||p.apiName))||'';");
        b.append("window.__sesameMtopCalls=(window.__sesameMtopCalls||0)+1;");
        b.append("window.__sesameLastApi=api;");
        b.append("var data=(p&&p.data)||{};");
        b.append("if(!api){done(cb,{success:false,error:1,errorMessage:'mock-no-api'});return;}");
        b.append("var raw='';");
        b.append("try{if(window.SesameNative&&window.SesameNative.ping()){");
        b.append("raw=window.SesameNative.mtopCall(api,JSON.stringify(data));}}catch(e){}");
        b.append("var j=null;try{if(raw&&raw.length>1)j=JSON.parse(raw)}catch(e){}");
        b.append("if(j){");
        b.append("var okk=false;try{okk=!!(j.ret&&(''+j.ret[0]).indexOf('SUCCESS')===0)}catch(e){}");
        b.append("var r={success:okk,error:okk?0:1,data:j};");
        b.append("for(var k0 in j)if(!(k0 in r))r[k0]=j[k0];");
        b.append("done(cb,r);return;}");
        b.append("var v=(p&&p.v)||'1.0';var type=((p&&p.type)||'GET').toUpperCase();");
        b.append("var base='https://acs.m.taobao.com/gw/'+api.toLowerCase()+'/'+v+'/';");
        b.append("var q='jsv=2.7.2&appKey=12574478&t='+Date.now()"
                + "+'&api='+encodeURIComponent(api)+'&v='+encodeURIComponent(v)"
                + "+'&type='+type+'&dataType=json&H5Request=true&data='+encodeURIComponent(JSON.stringify(data));");
        b.append("var xhr=new XMLHttpRequest();");
        b.append("xhr.open(type==='POST'?'POST':'GET',type==='POST'?base:(base+'?'+q),true);");
        b.append("xhr.withCredentials=true;");
        b.append("xhr.setRequestHeader('Content-Type','application/x-www-form-urlencoded');");
        b.append("xhr.onload=function(){var jj=null;try{jj=JSON.parse(xhr.responseText)}catch(e){}");
        b.append("var ok2=false;try{ok2=!!(jj&&jj.ret&&jj.ret[0]&&(''+jj.ret[0]).indexOf('SUCCESS')===0)}catch(e){}");
        b.append("var rr={success:ok2,error:ok2?0:1,data:jj};");
        b.append("if(jj){for(var kk in jj)if(!(kk in rr))rr[kk]=jj[kk];}");
        b.append("done(cb,rr)};");
        b.append("xhr.onerror=function(){done(cb,{success:false,error:1,errorMessage:'mock-mtop-net'})};");
        b.append("xhr.send(type==='POST'?q:null);");
        b.append("}catch(e){done(cb,{success:false,error:1,errorMessage:'mock-mtop:'+e})}};");
        // --- 对外对象 ---
        b.append("var B={};");
        b.append("B.call=function(api,p,cb){");
        b.append("if(typeof p==='function'){cb=p;p={}}");
        b.append("var f=API[api];");
        b.append("if(f){try{f(p||{},cb)}catch(e){done(cb,{success:false,error:1,errorMessage:'mock-call:'+e})}}");
        b.append("else{setTimeout(function(){done(cb,{success:true})},0)}");
        b.append("};");
        b.append("B.on=function(ev,h){if(!ev||!h)return;L[ev]=(L[ev]||[]).concat([h])};");
        b.append("B.off=function(ev,h){var a=L[ev]||[];var i=a.indexOf(h);if(i>=0)a.splice(i,1)};");
        b.append("B.emit=function(ev,d){fire(ev,d)};");
        b.append("B.ready=function(cb){if(window.__sesameBridgeReady){setTimeout(function(){try{cb&&cb()}catch(e){}},0)}"
                + "else{L['AlipayJSBridgeReady']=(L['AlipayJSBridgeReady']||[]).concat([cb])}};");
        b.append("B.registerHandler=function(n,fn){window.__sesameHandlers=window.__sesameHandlers||{};"
                + "window.__sesameHandlers[n]=fn};");
        // 页面还会用到的几个别名, 缺一个就在 Promise 里抛 "reading 'jsApi'"
        b.append("B.jsApi={};B.jsapi={};B.h5=1;B.version='1.0';");
        // 整个 bridge 套 Proxy: 未知字段一律给万能空对象, 杜绝 undefined 链
        b.append("var BX=B;");
        b.append("try{BX=new Proxy(B,{get:function(t,k){");
        b.append("if(k in t)return t[k];");
        b.append("if(k==='then')return undefined;");
        b.append("return __any('B.'+String(k));");
        b.append("},has:function(){return true}})}catch(e){}");
        b.append("window.AlipayJSBridge=BX;");
        b.append("try{window.APJSBridge=BX;}catch(e){}");
        b.append("try{window.alipayBridge=BX;}catch(e){}");
        b.append("try{window.my=BX;}catch(e){}");
        b.append("try{window.h5App=BX;}catch(e){}");
        b.append("try{window.nebula=BX;}catch(e){}");
        b.append("try{if(!window.AP)window.AP=BX;}catch(e){}");
        b.append("window.__sesameBridgeReady=true;");
        // 依次触发页面等待的几个事件
        b.append("setTimeout(function(){fire('AlipayJSBridgeReady',{})},0);");
        b.append("setTimeout(function(){fire('bridgeReady',{})},10);");
        b.append("setTimeout(function(){fire('resume',{})},30);");
        b.append("})();");
        return b.toString();
    }

    /** 把 JS 包在 script 标签里, 用于插入 HTML。 */
    static String scriptTag(String userId) {
        return "<script>" + js(userId) + "</script>";
    }

    private static String q(String s) {
        StringBuilder b = new StringBuilder(s.length() + 2);
        b.append('\'');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'' || c == '\\') {
                b.append('\\').append(c);
            } else if (c == '\n') {
                b.append("\\n");
            } else if (c == '\r') {
                b.append("\\r");
            } else {
                b.append(c);
            }
        }
        b.append('\'');
        return b.toString();
    }
}
