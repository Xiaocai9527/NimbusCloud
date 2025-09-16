document.addEventListener('DOMContentLoaded', () => {
    const fileContainer = document.getElementById('file-container');
    const breadcrumb = document.getElementById('breadcrumb');
    const searchBox = document.getElementById('search-box');

    // Global Search Elements
    const globalSearchBtn = document.getElementById('global-search-btn');
    const searchModal = document.getElementById('search-modal');
    const modalCloseBtn = document.getElementById('modal-close-btn');
    const searchResultsContainer = document.getElementById('search-results-container');

    let currentPath = '';
    let allFiles = []; // Store all files for the current directory for searching

    // --- API Fetching ---
    async function fetchFiles(path) {
        const requestPath = path === '' ? '/' : path;
        try {
            const response = await fetch(`/api/files/list?path=${encodeURIComponent(requestPath)}`);
            if (!response.ok) {
                if (response.status === 401) {
                    localStorage.removeItem('isLoggedIn');
                    window.location.href = '/login.html';
                }
                throw new Error(`Network response was not ok: ${response.statusText}`);
            }
            return await response.json();
        } catch (error) {
            console.error('Failed to fetch files:', error);
            if (error.message.includes('401')) {
                 localStorage.removeItem('isLoggedIn');
                 window.location.href = '/login.html';
            }
            alert('无法加载文件列表，请检查连接或重新登录。');
            return [];
        }
    }

    async function fetchGlobalSearch(query) {
        try {
            const response = await fetch(`/api/files/search?q=${encodeURIComponent(query)}`);
            if (!response.ok) {
                throw new Error(`Network response was not ok: ${response.statusText}`);
            }
            return await response.json();
        } catch (error) {
            console.error('Failed to fetch search results:', error);
            alert('全局搜索失败，请检查服务器连接。');
            return null;
        }
    }

    // --- Rendering ---
    function renderFiles(files) {
        fileContainer.innerHTML = '';
        if (files.length === 0) {
            // This part is now primarily for an empty directory, not search results.
            fileContainer.innerHTML = '<p>这个文件夹是空的</p>';
            return;
        }
        files.forEach(file => {
            const fileItem = document.createElement('div');
            fileItem.className = 'file-item';
            fileItem.dataset.name = file.name;
            fileItem.dataset.type = file.type;
            const iconClass = file.type === 'directory' ? 'icon-directory' : 'icon-file';
            const fileSize = file.type === 'file' ? formatBytes(file.size) : '';
            fileItem.innerHTML = `
                <div class="file-icon ${iconClass}"></div>
                <div class="file-name">${file.name}</div>
                <div class="file-info">${fileSize}</div>
            `;
            fileContainer.appendChild(fileItem);
        });
    }

    function renderBreadcrumb(path) {
        breadcrumb.innerHTML = '';
        const parts = path.split('/').filter(p => p);
        const rootLink = document.createElement('a');
        rootLink.href = '#';
        rootLink.textContent = '主目录';
        rootLink.dataset.path = '';
        breadcrumb.appendChild(rootLink);
        let currentCrumbPath = '';
        parts.forEach(part => {
            currentCrumbPath += `/${part}`;
            const separator = document.createElement('span');
            separator.textContent = '/';
            breadcrumb.appendChild(separator);
            const partLink = document.createElement('a');
            partLink.href = '#';
            partLink.textContent = part;
            partLink.dataset.path = currentCrumbPath;
            breadcrumb.appendChild(partLink);
        });
    }

    // --- Event Handlers ---
    async function navigateTo(path) {
        currentPath = path;
        const files = await fetchFiles(path);
        allFiles = files;
        renderFiles(files);
        renderBreadcrumb(path);
        searchBox.value = '';
    }

    fileContainer.addEventListener('click', (e) => {
        const target = e.target.closest('.file-item');
        if (!target) return;
        const type = target.dataset.type;
        const name = target.dataset.name;
        if (type === 'directory') {
            const newPath = currentPath ? `${currentPath}/${name}` : name;
            navigateTo(newPath);
        } else {
            const filePath = currentPath ? `${currentPath}/${name}` : name;
            window.open(`/${encodeURIComponent(filePath)}`, '_blank');
        }
    });

    breadcrumb.addEventListener('click', (e) => {
        e.preventDefault();
        const target = e.target.closest('a');
        if (!target) return;
        navigateTo(target.dataset.path);
    });

    searchBox.addEventListener('input', () => {
        const searchTerm = searchBox.value.toLowerCase().trim();
        if (!searchTerm) {
            renderFiles(allFiles);
            return;
        }
        const filteredFiles = allFiles.filter(file => file.name.toLowerCase().includes(searchTerm));
        if (filteredFiles.length === 0) {
            fileContainer.innerHTML = `<p>在当前目录未找到“${searchBox.value}”</p>`;
        } else {
            renderFiles(filteredFiles);
        }
    });

    // --- Global Search Logic ---
    globalSearchBtn.addEventListener('click', async () => {
        const query = searchBox.value.trim();
        if (!query) {
            alert('请输入搜索关键词。');
            return;
        }
        
        searchModal.style.display = 'flex';
        searchResultsContainer.innerHTML = '<div class="loader"></div>';

        const results = await fetchGlobalSearch(query);

        if (results) {
            renderSearchResults(results, query);
        } else {
            searchResultsContainer.innerHTML = '<p>搜索时发生错误。</p>';
        }
    });

    function renderSearchResults(results, query) {
        searchResultsContainer.innerHTML = '';
        if (results.length === 0) {
            searchResultsContainer.innerHTML = `<p>在整个云盘中未找到与“${query}”匹配的文件或内容。</p>`;
            return;
        }

        const queryRegex = new RegExp(`(${query.replace(/[-\/\\^$*+?.()|[\]{}]/g, '\\$&')})`, 'gi');

        results.forEach(result => {
            const item = document.createElement('div');
            item.className = 'search-result-item';
            item.dataset.path = result.path.replace(/^\\|^igurative/, ''); // Normalize path
            item.dataset.name = result.name;

            const highlightedName = result.name.replace(queryRegex, '<strong>$1</strong>');
            const highlightedSnippet = result.snippet ? result.snippet.replace(queryRegex, '<strong>$1</strong>') : '';

            item.innerHTML = `
                <div class="file-icon icon-file"></div>
                <div class="search-result-details">
                    <div class="search-result-name">${highlightedName}</div>
                    <div class="search-result-path">${result.path || '/'}</div>
                    ${result.snippet ? `<div class="search-result-snippet">${highlightedSnippet}</div>` : ''}
                </div>
            `;
            searchResultsContainer.appendChild(item);
        });
    }

    searchResultsContainer.addEventListener('click', (e) => {
        const target = e.target.closest('.search-result-item');
        if (!target) return;

        const path = target.dataset.path;
        const name = target.dataset.name;
        
        // Combine path and name to form the full file path
        // Ensure no double slashes if path is root ('/')
        const fullPath = path ? `${path}/${name}` : name;
        
        // Open the file directly in a new tab, without closing the modal
        window.open(`/${encodeURIComponent(fullPath)}`, '_blank');
    });

    function closeSearchModal() {
        searchModal.style.display = 'none';
    }

    modalCloseBtn.addEventListener('click', closeSearchModal);
    searchModal.addEventListener('click', (e) => {
        if (e.target === searchModal) {
            closeSearchModal();
        }
    });

    // --- Utility Functions ---
    function formatBytes(bytes, decimals = 2) {
        if (bytes === 0) return '0 Bytes';
        const k = 1024;
        const dm = decimals < 0 ? 0 : decimals;
        const sizes = ['Bytes', 'KB', 'MB', 'GB', 'TB'];
        const i = Math.floor(Math.log(bytes) / Math.log(k));
        return parseFloat((bytes / Math.pow(k, i)).toFixed(dm)) + ' ' + sizes[i];
    }

    // --- Initial Load ---
    navigateTo('');
});


// --- Drag and Drop Upload ---
document.addEventListener('dragenter', (e) => {
    e.preventDefault();
    e.stopPropagation();
    document.body.classList.add('dragging');
}, false);

document.addEventListener('dragover', (e) => {
    e.preventDefault();
    e.stopPropagation();
}, false);

document.addEventListener('dragleave', (e) => {
    e.preventDefault();
    e.stopPropagation();
    setTimeout(() => {
        document.body.classList.remove('dragging');
    }, 100);
}, false);

document.addEventListener('drop', (e) => {
    e.preventDefault();
    e.stopPropagation();
    document.body.classList.remove('dragging');
    const files = e.dataTransfer.files;
    if (files.length > 0) {
        uploadFiles(files);
    }
}, false);

// --- Button Click Upload ---
const uploadButton = document.getElementById('upload-btn');
const fileInput = document.getElementById('file-input');

uploadButton.addEventListener('click', () => {
    fileInput.click();
});

fileInput.addEventListener('change', () => {
    if (fileInput.files.length > 0) {
        uploadFiles(fileInput.files);
    }
});


// --- Upload Logic ---
async function uploadFiles(files) {
    const breadcrumbLinks = document.querySelectorAll('#breadcrumb a');
    const currentPath = breadcrumbLinks.length > 0 ? breadcrumbLinks[breadcrumbLinks.length - 1].dataset.path : '';
    const formData = new FormData();
    formData.append('path', currentPath);
    for (const file of files) {
        formData.append('files', file);
    }
    try {
        const response = await fetch('/api/files/upload', {
            method: 'POST',
            body: formData
        });
        if (response.ok) {
            alert('文件上传成功！');
            const breadcrumbLinks = document.querySelectorAll('#breadcrumb a');
            const currentPath = breadcrumbLinks.length > 0 ? breadcrumbLinks[breadcrumbLinks.length - 1].dataset.path : '';
            document.querySelector(`#breadcrumb a[data-path="${currentPath}"]`).click();
        } else {
            const errorData = await response.json();
            throw new Error(errorData.message || '上传失败');
        }
    } catch (error) {
        console.error('Upload error:', error);
        alert(`上传出错: ${error.message}`);
    }
}
