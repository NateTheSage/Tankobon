/* Hendroid : the app's bridges are message channels (JsBridge), only present on the site's own pages */
if (typeof origFetch === 'undefined') {
    const bridgeAsk = (bridge, method, args) => new Promise((resolve) => {
        const id = Math.random().toString(36).slice(2);
        const timer = setTimeout(() => { bridge.removeEventListener('message', onReply); resolve(null); }, 2000);
        const onReply = (e) => {
            let reply;
            try { reply = JSON.parse(e.data); } catch (err) { return; }
            if (reply.id !== id) return;
            clearTimeout(timer);
            bridge.removeEventListener('message', onReply);
            resolve(reply.r);
        };
        bridge.addEventListener('message', onReply);
        bridge.postMessage(JSON.stringify({ m: method, a: args, id: id }));
    });
    const asText = (value) => (value === undefined || value === null) ? "" : ((typeof value === 'string') ? value : String(value));
    const urlOf = (input) => (input instanceof Request) ? input.url : asText(input);

    const origFetch = fetch; /* window.fetch*/
    fetch = async (...args) => {
      /* console.log("fetch called with args:", args);*/

      /* Send the calling args to the app, and wait until it has recorded them */
      if (typeof (fetchHandler) != 'undefined') {
        var body = "";
        if (args.length > 1) body = args[1].body;
        await bridgeAsk(fetchHandler, "onFetchCall", [urlOf(args[0]), asText(body)]);
      }

      const response = await origFetch(...args);

      /* Send the response to the app if handler is set */
      if (typeof (fetchResponseHandler) != 'undefined') {
         var body = "";
         if (args.length > 1) body = args[1].body;
         const resClone = response.clone();
         const resBody = await resClone.text();
         fetchResponseHandler.postMessage(JSON.stringify({ m: "onCall", a: [urlOf(args[0]), asText(body), resBody] }));
      }

      /* the original response is resolved unmodified */
      return response;
    };
}
