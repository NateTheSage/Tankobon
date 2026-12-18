/* Hendroid : the app's bridges are message channels (JsBridge), only present on the site's own pages */
if (typeof this.origOpen === 'undefined') {
   XMLHttpRequest.prototype.origOpen = XMLHttpRequest.prototype.open;
   XMLHttpRequest.prototype.open = function(method, url, async, user, password) {
       this.recordedMethod = method;
       this.recordedUrl = url;
       this.recordedAsync = (async !== false);
       if (arguments.length > 2) this.origOpen(method, url, async, user, password);
       else this.origOpen(method, url);
   };
   XMLHttpRequest.prototype.origSend = XMLHttpRequest.prototype.send;
   XMLHttpRequest.prototype.send = function(body) {
       /* console.log("xhr called with args:", this.recordedMethod, this.recordedUrl, body); */
       if (typeof (xhrHandler) == 'undefined') { this.origSend(body); return; }
       const text = (body === undefined || body === null) ? "" : ((typeof body === 'string') ? body : String(body));
       const message = JSON.stringify({ m: "onXhrCall", a: [String(this.recordedMethod), String(this.recordedUrl), text] });
       if (!this.recordedAsync) {
           /* Synchronous requests can't wait for the app */
           xhrHandler.postMessage(message);
           this.origSend(body);
           return;
       }
       /* Send once the app has recorded the call, so that it knows the body when the request goes out */
       const xhr = this;
       const id = Math.random().toString(36).slice(2);
       let sent = false;
       const go = () => { if (sent) return; sent = true; xhrHandler.removeEventListener('message', onReply); xhr.origSend(body); };
       const onReply = (e) => {
           let reply;
           try { reply = JSON.parse(e.data); } catch (err) { return; }
           if (reply.id === id) go();
       };
       xhrHandler.addEventListener('message', onReply);
       setTimeout(go, 2000);
       xhrHandler.postMessage(JSON.stringify({ m: "onXhrCall", a: [String(this.recordedMethod), String(this.recordedUrl), text], id: id }));
   };
}
