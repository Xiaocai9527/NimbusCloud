document.addEventListener('DOMContentLoaded', () => {
    const fileContainer = document.getElementById('file-container');
    const breadcrumb = document.getElementById('breadcrumb');
    const searchBox = document.getElementById('search-box');

    let currentPath = '';
    let allFiles = []; // Store all files for the current directory for searching

    // --- API Fetching ---
    async function fetchFiles(path) {
        // 关键修复：当 path 为空时，明确请求根目录 "/"，以绕开后端 bug
        const requestPath = path === '' ? '/' : path;
        try {
            const response = await fetch(`/api/files/list?path=${encodeURIComponent(requestPath)}`);
            if (!response.ok) {
                if (response.status === 401) {
                    // 如果未授权，清除登录标志并重定向到登录页
                    localStorage.removeItem('isLoggedIn');
                    window.location.href = '/login.html';
                }
                throw new Error(`Network response was not ok: ${response.statusText}`);
            }
            return await response.json();
        } catch (error) {
            console.error('Failed to fetch files:', error);
            // 在 catch 块中也检查一下，以防是网络错误但实际上是登录问题
            if (error.message.includes('401')) {
                 localStorage.removeItem('isLoggedIn');
                 window.location.href = '/login.html';
            }
            alert('无法加载文件列表，请检查连接或重新登录。');
            return [];
        }
    }

    // --- Rendering ---
    function renderFiles(files) {
        fileContainer.innerHTML = '';
        // allFiles = files; // Bug fix: Removed this line. Caching is now handled in navigateTo.

        if (files.length === 0) {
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
        allFiles = files; // Bug fix: Cache the full list of files for searching here.
        renderFiles(files);
        renderBreadcrumb(path);
        searchBox.value = ''; // Clear search on navigation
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
            // Handle file click (e.g., download)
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
        const searchTerm = searchBox.value.toLowerCase();
        const filteredFiles = allFiles.filter(file => file.name.toLowerCase().includes(searchTerm));
        renderFiles(filteredFiles);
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
    // Add a small delay to prevent flickering when moving over child elements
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
    // Get current path from the breadcrumb's last element or default to root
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
            // Headers are not needed; the browser sets multipart/form-data with the boundary
        });

        if (response.ok) {
            alert('文件上传成功！');
            // Refresh the file list
            const breadcrumbLinks = document.querySelectorAll('#breadcrumb a');
            const currentPath = breadcrumbLinks.length > 0 ? breadcrumbLinks[breadcrumbLinks.length - 1].dataset.path : '';
            // This is a bit of a hack to re-trigger navigation. A more robust solution
            // might involve a dedicated refresh function.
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