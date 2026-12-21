/* Tankobon : the app's bridges are message channels (JsBridge), only present on the site's own pages */
function bridgeAsk(bridgeName, method, args) {
    return new Promise((resolve) => {
        const bridge = window[bridgeName];
        if (typeof (bridge) == 'undefined') { resolve(null); return; }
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
}

document.addEventListener("DOMContentLoaded", function () {
    addCustomCss();

    if (document.URL.includes(".php")) {
        markBooksPhp()
    } else {
        markBooks();
    }

});

function addCustomCss() {
    var customCss = document.createElement("style");

    customCss.setAttribute("type", "text/css");
    bridgeAsk("pixivJsInterface", "getPixivCustomCss", []).then((css) => {
        customCss.textContent = (css == null) ? "" : css;
        document.head.append(customCss);
    });
}

function markBooks() {
    var observerTarget = document.querySelector("div#wrapper");
    var observer = new MutationObserver((mutations) => {
        for (let i of mutations) {
            var target = i.addedNodes[0];

            if (typeof (target) != 'undefined') {
                if (target.nodeType == 1) {
                    targetClassAttr = target.getAttribute("class");
                    if ((targetClassAttr == "thumb") || (targetClassAttr == "thumbnail-link")) {
                        var markTarget = target.closest("a[href]");
                    } else if ((targetClassAttr == "works-item-illust works-item grid no-padding")) {
                        var markTarget = target.firstChild;
                    }
                    if (typeof (markTarget) != 'undefined') {
                        markBook(markTarget);
                    }
                }
            }
        }
    });

    var option = {
        childList: true,
        subtree: true
    };

    observer.observe(observerTarget, option);
}

function markBooksPhp() {
    var targets = document.querySelectorAll(".imgbox");

    for (let target of targets) {
        var markTarget = target.firstChild;
        markBook(markTarget);
    }
}

function markBook(markTarget) {
    var targetBookId = markTarget.getAttribute("href").replace("/en", '').replace("/a", "a").concat("/");
    bridgeAsk("pixivJsInterface", "isMarkable", [targetBookId]).then((result) => applyMark(markTarget, result));
}

function applyMark(markTarget, result) {
    if (result == 1) {
        markTarget.classList.add('watermarked');
    } else if (result == 2) {
        markTarget.classList.add("watermarked-merged");
    } else {
        var classList = markTarget.classList;
        if (classList.contains("watermarked")) {
            markTarget.classList.remove("watermarked");
        } else if (classList.contains("watermarked-merged")) {
            markTarget.classList.remove("watermarked-merged");
        }
    }
}