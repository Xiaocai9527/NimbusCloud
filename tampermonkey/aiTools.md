# 油猴脚本
### 页面添加编辑功能
```js
// ==UserScript==
// @name         页面编辑按钮
// @namespace    http://tampermonkey.net/
// @version      0.1
// @description  在指定页面添加编辑按钮，并将当前页面的源代码放入编辑框中。
// @author       You
// @match        https://xiaocai.space/notes/mynotes/*
// @grant        none
// @run-at       document-end
// ==/UserScript==

(function() {
    'use strict';

    // 等待 3 秒后执行代码
    setTimeout(function() {
        console.log('进入 setTimeout 回调函数');
        // 创建编辑按钮
        var editButton = document.createElement('button');
        editButton.innerHTML = '编辑';
        editButton.style.position = 'fixed';
        editButton.style.top = '10px';
        editButton.style.right = '10px';
        editButton.style.width = '100px';
        editButton.style.height = '40px';
        editButton.style.marginTop = '10px';
        editButton.style.marginRight = '10px';

        editButton.addEventListener('click', function() {
            // 使用 XMLHttpRequest 获取网页源代码
            var xhr = new XMLHttpRequest();
            console.log('XMLHttpRequest 状态变化：', xhr.readyState, xhr.status);
            xhr.open('GET', window.location.href, true);
            xhr.onreadystatechange = function() {
                if (xhr.readyState == 4 && xhr.status == 200) {
                    console.log('成功获取页面内容');
                    // 创建编辑框并将网页源代码放入其中
                    var editText = document.createElement('textarea');
                    editText.style.position = 'fixed';
                    editText.style.top = '0';
                    editText.style.left = '0';
                    editText.style.width = '100%';
                    editText.style.height = '100%';
                    // editText.style.margin = '10px'; // 上下左右边距
                    editText.value = xhr.responseText;

                    // 替换页面内容为编辑框
                    document.body.innerHTML = '';
                    document.body.appendChild(editText);

                    // 创建更新按钮
                    var updateButton = document.createElement('button');
                    updateButton.innerHTML = '更新';
                    updateButton.style.position = 'fixed';
                    updateButton.style.bottom = '10px';
                    updateButton.style.right = '10px';
                    updateButton.style.width = '100px';
                    updateButton.style.height = '40px';
                    updateButton.style.marginBottom = '10px';
                    updateButton.style.marginRight = '10px';

                    updateButton.addEventListener('click', function() {
                        // 在这里处理更新逻辑
                        alert('更新按钮被点击！');
                    });

                    document.body.appendChild(updateButton);
                }
            };
            xhr.send();
        });

        // 检查是否满足条件，添加编辑按钮
        document.body.appendChild(editButton);
    }, 3000); // 延迟 3 秒（3000 毫秒）执行
})();

```

### 刷新 accessToken 脚本
```js
// ==UserScript==
// @name         Extract AccessToken
// @namespace    http://your.namespace.here/
// @version      0.1
// @description  Extract AccessToken from API response every 5 minutes
// @author       You
// @match        https://ai.xiaocai.space/
// @grant        GM_xmlhttpRequest
// @run-at       document-start
// ==/UserScript==

(function() {
    'use strict';

    function fetchAccessToken() {
        // 替换成实际的接口URL
        var apiUrl = 'https://chat.openai.com/api/auth/session';
        var addTokenApiUrl = 'https://xiaocai.space/rest/api/v1/admin/addToken';

        // 发送请求获取数据
        GM_xmlhttpRequest({
            method: 'GET',
            url: apiUrl,
            onload: function(response) {
                try {
                    // 解析 JSON 数据
                    var data = JSON.parse(response.responseText);

                    // 提取 accessToken 属性值
                    var accessToken = data.accessToken;

                    // 在控制台输出 accessToken
                    console.log('AccessToken:', accessToken);

                    // 发送请求将 accessToken 发送到另一个 API
                    GM_xmlhttpRequest({
                        method: 'POST',
                        url: addTokenApiUrl,
                        headers: {
                            'Content-Type': 'application/json',
                        },
                        data: accessToken,
                        onload: function(response) {
                            console.log('Token added successfully:', response.responseText);
                        },
                        onerror: function(error) {
                            console.error('Error adding token:', error);
                        },
                    });

                    // 在这里可以将 accessToken 注入到页面中，或者进行其他操作
                    // 例如，可以通过 DOM 操作将它显示在页面上
                } catch (error) {
                    console.error('Error parsing JSON:', error);
                }
            },
            onerror: function(error) {
                console.error('Error making request:', error);
            }
        });
    }

    // 初次运行
    fetchAccessToken();

    // 每5分钟执行一次
    setInterval(fetchAccessToken, 20 * 60 * 1000); // 5分钟 = 5 * 60秒 * 1000毫秒
})();
```