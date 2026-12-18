function getSVG(deviceId){
    if(deviceId==1||deviceId==2)return "td"
    else if(deviceId==3||deviceId==4)return "sjj"
    else if(deviceId==5)return "gzm"
    else if(deviceId==6)return "sjk"
    else if(deviceId==7)return "hj"
    else return "pl"

}
// 数据映射函数：将输入值从一个范围映射到另一个范围
function mapValue(value, inMin, inMax, outMin, outMax) {
    return ((value - inMin) * (outMax - outMin)) / (inMax - inMin) + outMin;
}

// 数据映射函数：根据高度值计算吊钩的Y轴位置
function heightToYPosition(height, minHeight = 0, maxHeight = 100) {
    // 假设在3D场景中，吊钩的高度范围对应Y轴的特定范围
    // 这里假设最小高度对应Y=0，最大高度对应Y=30
    return mapValue(height, minHeight, maxHeight, 0, 30);
}

/**
 * 将角度值转换为弧度制
 * @param {number} degrees 角度值
 * @returns {number} 弧度值
 */
function degreesToRadians(degrees) {
    return degrees * (Math.PI / 180);
}

/**
 * 将0~50范围的值映射到-3400~3400范围（前臂小车映射函数）
 * @param {number} value 0~50范围内的值
 * @returns {number} -3400~3400范围内的映射值
 */
function mapTrolleyPosition(value) {
    // 确保输入值在有效范围内
    const clampedValue = Math.max(0, Math.min(50, value));
    // 线性映射公式: newValue = (value - oldMin) * (newMax - newMin) / (oldMax - oldMin) + newMin
    return (clampedValue - 0) * (3400 - (-3400)) / (50 - 0) + (-3400);
}

/**
 * 将0~60范围的值映射到-4600~1600范围
 * @param {number} value 0~60范围内的值
 * @returns {number} -4600~1600范围内的映射值
 */
function mapHookHeight(value) {
    // 确保输入值在有效范围内
    const clampedValue = Math.max(0, Math.min(60, value));
    // 线性映射公式: newValue = (value - oldMin) * (newMax - newMin) / (oldMax - oldMin) + newMin
    return (clampedValue - 0) * (1600 - (-4600)) / (60 - 0) + (-4600);
}
console.log(`前臂小车映射范围：${mapTrolleyPosition(0)},${mapTrolleyPosition(50)}`)
console.log(`吊钩高度映射范围：${mapHookHeight(0)},${mapHookHeight(60)}`)
class TCPSimulator {
    constructor() {
        this.socket = io();
        this.autoScroll = true;
        this.logFilter = 'all';
        this.deviceConfig = {};
        this.currentEditingDevice = null;
        this.pendingDisconnectGroup = null;
        // 场景、相机、渲染器
        this.rotationCenter = new THREE.Vector3(0, -14, 14);
        this.scene = new THREE.Scene();
        this.renderer = new THREE.WebGLRenderer({ antialias: true });
        this.camera = new THREE.PerspectiveCamera(75, 800 / 600, 0.1, 1000);
        this.renderer.setSize(600, 400);
        this.controls = null
        //模型组件和参数
        this.plane002 = null
        this.trolley = null;
        this.hook = null;
        this.rope = null;
        this.trolleyPosition = 0;
        this.hookHeight
        this.showTC = false;

        // 塔吊参数的平均值
        this.liftingPointHeightAvg = 0;
        this.liftingPointHeightUnloadAvg = 0;
        this.liftingPointRadiusAvg = 0;
        this.liftingPointRadiusUnloadAvg = 0;
        this.startAngleAvg = 0;
        this.endAngleAvg = 0;
        //动画帧
        this.animationFrame = 601;

        this.init();
    }

    async init() {
        await this.loadDeviceConfig();
        this.bindEvents();
        this.setupSocketListeners();
        this.init3D();
    }
    //加载3D模型
    async init3D() {
        this.scene.background = new THREE.Color(0xf0f0f0);
        this.camera.position.set(50, 30, 50);
        //控制器，用于捕捉鼠标缩放及视角操作
        this.controls = new THREE.OrbitControls(this.camera, this.renderer.domElement);
        this.controls.enableDamping = true;//设置阻尼效果，模型视角移动时会有加减速，使视角操作更自然流畅
        // 光源，设置两个光源，使其没有暗面
        const ambientLight = new THREE.AmbientLight(0xffffff, 0.6);
        this.scene.add(ambientLight);
        const directionalLight = new THREE.DirectionalLight(0xffffff, 0.9);
        directionalLight.position.set(20, 30, 25);
        this.scene.add(directionalLight);
        const loader = new THREE.GLTFLoader();
        let that = this;
        // 加载glb模型
        loader.load(
            // 模型路径（替换为你的glb文件路径）
            'tdcfv2.glb',
            // 加载成功的回调函数
            function (gltf) {
                // gltf对象包含场景、模型等信息，将模型添加到场景
                const model = gltf.scene;
                that.scene.add(model);
                console.log('模型加载成功');
                // 查找主部件
                findNestedPart(model, "Plane002", (part) => {
                    that.plane002 = part;
                    console.log("找到Plane002主部件");

                    // 在Plane002下查找子组件
                    part.traverse(child => {
                        switch (child.name) {
                            case "Plane002_Material_#44_0001":
                                that.trolley = child;
                                break;
                            case "Plane002_Material_#44_0002":
                                that.hook = child;
                                break;
                            case "Plane002_Material_#44_0003":
                                that.rope = child; // 保留模型自带吊线
                                console.log("找到模型自带吊线组件:", child.name);
                                break;
                        }
                    });

                    // 验证组件是否找到
                    if (!that.trolley) console.warn("未找到小车组件(Plane002_Material_#44_0001)");
                    if (!that.hook) console.warn("未找到吊钩组件(Plane002_Material_#44_0002)");
                    if (!that.rope) console.warn("未找到吊线组件(Plane002_Material_#44_0003)");

                    // 初始化位置
                    // updateTrolleyPosition(false);
                    // updateHookAndRope();
                });
            },
            // 加载进度的回调函数（可选）
            function (xhr) {
                console.log((xhr.loaded / xhr.total * 100) + '% 已加载');
            },

            // 加载失败的回调函数（可选）
            function (error) {
                console.error('加载出错:', error);
            }
        );

    }

    async loadDeviceConfig() {
        try {
            const response = await fetch('/api/config');
            this.deviceConfig = await response.json();
        } catch (error) {
            console.error('加载设备配置失败:', error);
        }
    }

    bindEvents() {
        // 清空日志
        document.getElementById('clearLog').addEventListener('click', () => {
            document.getElementById('logContent').innerHTML = '';
        });

        // 切换自动滚动
        document.getElementById('toggleAutoScroll').addEventListener('click', (e) => {
            this.autoScroll = !this.autoScroll;
            e.target.textContent = `自动滚动: ${this.autoScroll ? '开启' : '关闭'}`;
        });

        // 日志筛选
        document.getElementById('logFilter').addEventListener('change', (e) => {
            this.logFilter = e.target.value;
            this.filterLogs();
        });

        // 模态框关闭
        document.querySelectorAll('.close').forEach(closeBtn => {
            closeBtn.addEventListener('click', () => {
                this.closeModals();
            });
        });

        // 配置保存
        document.getElementById('saveConfig').addEventListener('click', () => {
            this.saveDeviceConfig();
        });

        // 配置取消
        document.getElementById('cancelConfig').addEventListener('click', () => {
            this.closeModals();
        });

        // 确认断开连接
        document.getElementById('confirmDisconnect').addEventListener('click', () => {
            this.confirmDisconnect();
        });

        // 取消断开连接
        document.getElementById('cancelDisconnect').addEventListener('click', () => {
            this.closeModals();
        });

        // 点击模态框外部关闭
        window.addEventListener('click', (e) => {
            const modals = document.querySelectorAll('.modal');
            modals.forEach(modal => {
                if (e.target === modal) {
                    this.closeModals();
                }
            });
        });
        // 监听配置表单输入变化以触发动画和计算平均值
        document.addEventListener('input', (e) => {
            // 如果是塔吊类型
            if (this.currentEditingDevice && (this.currentEditingDevice === 1 || this.currentEditingDevice === 2) &&
                e.target.closest('#configForm')) {

                // 监听起吊高度、卸载高度、起吊半径、卸载半径、起始角度、结束角度的变化
                if (e.target.id.includes('liftingPointHeight') || e.target.id.includes('liftingPointRadius') || e.target.id.includes('startAngle') || e.target.id.includes('endAngle')) {
                    console.log(e.target.value);
                    // 获取相关输入字段的值
                    const liftingPointHeightMin = document.getElementById('min_liftingPointHeight');
                    const liftingPointHeightMax = document.getElementById('max_liftingPointHeight');
                    const liftingPointHeightUnloadMin = document.getElementById('min_liftingPointHeightUnload');
                    const liftingPointHeightUnloadMax = document.getElementById('max_liftingPointHeightUnload');
                    const liftingPointRadiusMin = document.getElementById('min_liftingPointRadius');
                    const liftingPointRadiusMax = document.getElementById('max_liftingPointRadius');
                    const liftingPointRadiusUnloadMin = document.getElementById('min_liftingPointRadiusUnload');
                    const liftingPointRadiusUnloadMax = document.getElementById('max_liftingPointRadiusUnload');
                    const startAngleMin = document.getElementById('min_startAngle');
                    const startAngleMax = document.getElementById('max_startAngle');
                    const endAngleMin = document.getElementById('min_endAngle');
                    const endAngleMax = document.getElementById('max_endAngle');

                    // 计算各个参数的最大值和最小值的平均值（(max+min)/2）并同步到构造函数中的变量
                    if (liftingPointHeightMin && liftingPointHeightMax &&
                        liftingPointHeightMin.value !== '' && liftingPointHeightMax.value !== '' &&
                        !isNaN(liftingPointHeightMin.value) && !isNaN(liftingPointHeightMax.value)) {
                        const min = parseFloat(liftingPointHeightMin.value);
                        const max = parseFloat(liftingPointHeightMax.value);
                        this.liftingPointHeightAvg = (min + max) / 2;
                        console.log('起吊高度的平均值:', this.liftingPointHeightAvg);
                    }

                    if (liftingPointHeightUnloadMin && liftingPointHeightUnloadMax &&
                        liftingPointHeightUnloadMin.value !== '' && liftingPointHeightUnloadMax.value !== '' &&
                        !isNaN(liftingPointHeightUnloadMin.value) && !isNaN(liftingPointHeightUnloadMax.value)) {
                        const min = parseFloat(liftingPointHeightUnloadMin.value);
                        const max = parseFloat(liftingPointHeightUnloadMax.value);
                        this.liftingPointHeightUnloadAvg = (min + max) / 2;
                        console.log('卸载高度的平均值:', this.liftingPointHeightUnloadAvg);
                    }

                    if (liftingPointRadiusMin && liftingPointRadiusMax &&
                        liftingPointRadiusMin.value !== '' && liftingPointRadiusMax.value !== '' &&
                        !isNaN(liftingPointRadiusMin.value) && !isNaN(liftingPointRadiusMax.value)) {
                        const min = parseFloat(liftingPointRadiusMin.value);
                        const max = parseFloat(liftingPointRadiusMax.value);
                        this.liftingPointRadiusAvg = (min + max) / 2;
                        console.log('起吊半径的平均值:', this.liftingPointRadiusAvg);
                    }

                    if (liftingPointRadiusUnloadMin && liftingPointRadiusUnloadMax &&
                        liftingPointRadiusUnloadMin.value !== '' && liftingPointRadiusUnloadMax.value !== '' &&
                        !isNaN(liftingPointRadiusUnloadMin.value) && !isNaN(liftingPointRadiusUnloadMax.value)) {
                        const min = parseFloat(liftingPointRadiusUnloadMin.value);
                        const max = parseFloat(liftingPointRadiusUnloadMax.value);
                        this.liftingPointRadiusUnloadAvg = (min + max) / 2;
                        console.log('卸载半径的平均值:', this.liftingPointRadiusUnloadAvg);
                    }

                    if (startAngleMin && startAngleMax &&
                        startAngleMin.value !== '' && startAngleMax.value !== '' &&
                        !isNaN(startAngleMin.value) && !isNaN(startAngleMax.value)) {
                        const min = parseFloat(startAngleMin.value);
                        const max = parseFloat(startAngleMax.value);
                        this.startAngleAvg = (min + max) / 2;
                        console.log('起始角度的平均值:', this.startAngleAvg);
                    }

                    if (endAngleMin && endAngleMax &&
                        endAngleMin.value !== '' && endAngleMax.value !== '' &&
                        !isNaN(endAngleMin.value) && !isNaN(endAngleMax.value)) {
                        const min = parseFloat(endAngleMin.value);
                        const max = parseFloat(endAngleMax.value);
                        this.endAngleAvg = (min + max) / 2;
                        console.log('结束角度的平均值:', this.endAngleAvg);
                    }
                    // 设置从开始进行动画播放
                    this.animationFrame = 0
                } 
                // 如果是塔吊实时数据
                else if (e.target.id.includes('rotation') || e.target.id.includes('height') || e.target.id.includes('amplitude')) {
                    // 获取并计算输入参数值
                    const min_rotation = document.getElementById('min_rotation');
                    const max_rotation = document.getElementById('max_rotation');
                    const min_height = document.getElementById('min_height');
                    const max_height = document.getElementById('max_height');
                    const min_amplitude = document.getElementById('min_amplitude');
                    const max_amplitude = document.getElementById('max_amplitude');
                    if (min_rotation && max_rotation &&
                        min_rotation.value !== '' && max_rotation.value !== '' &&
                        !isNaN(min_rotation.value) && !isNaN(max_rotation.value)) {
                        const min = parseFloat(min_rotation.value);
                        const max = parseFloat(max_rotation.value);
                        this.endAngleAvg = (min + max) / 2;
                    }
                    if (min_height && max_height &&
                        min_height.value !== '' && max_height.value !== '' &&
                        !isNaN(min_height.value) && !isNaN(max_height.value)) {
                        const min = parseFloat(min_height.value);
                        const max = parseFloat(max_height.value);
                        this.liftingPointHeightUnloadAvg = (min + max) / 2;
                    }
                    if (min_amplitude && max_amplitude &&
                        min_amplitude.value !== '' && max_amplitude.value !== '' &&
                        !isNaN(min_amplitude.value) && !isNaN(max_amplitude.value)) {
                        const min = parseFloat(min_amplitude.value);
                        const max = parseFloat(max_amplitude.value);
                        this.liftingPointRadiusUnloadAvg = (min + max)/2
                    }
                    // 只播放最后一帧
                    this.animationFrame = 600

                }
            }
        });
    }
    // 更新旋转角度
    updateRotationAngle(targetRadians) {
        if (!this.plane002) return;
        const delta = targetRadians - this.plane002.rotation.y;

        // 旋转塔吊主部件
        //先获取塔体的中心点与修正点之间的向量
        const offset = new THREE.Vector3().subVectors(this.plane002.position, this.rotationCenter);
        // 使这个向量沿着y轴执行旋转操作，旋转的角度为delta
        offset.applyAxisAngle(new THREE.Vector3(0, 1, 0), delta);
        //让塔体旋转
        this.plane002.rotation.y = targetRadians;
        //先设置塔体的位置为修正点，然后再加上偏移向量回到正常位置
        this.plane002.position.copy(this.rotationCenter).add(offset);
    }
    // 更新小车位置
    updateTrolleyPosition(trolleyPosition, hookHeight) {
        console.log('更新小车位置:', trolleyPosition, hookHeight);
        if (!this.trolley) return;
        // 设置小车位置
        this.trolley.position.set(trolleyPosition, 0, 0);
        this.updateHookAndRope(hookHeight)
    }
    // 更新吊钩和模型自带吊线
    updateHookAndRope(hookHeight) {
        if (!this.hook || !this.trolley || !this.rope) return;

        // 更新吊钩位置（保持在小车正下方）
        this.hook.position.x = this.trolley.position.x;
        this.hook.position.y = hookHeight + 100;//+100高度防止穿模
        //获取吊绳长度
        const box = new THREE.Box3().setFromObject(this.rope);
        let originalHeight = box.max.y - box.min.y; // 初始高度
        //更新高度缩放比例
        this.rope.scale.y = (1 - hookHeight / 1600);
        //同步更新吊绳位置
        this.rope.position.y = originalHeight * (1 - this.rope.scale.y) / 2;

        this.rope.position.x = this.trolley.position.x;
    }
    setupSocketListeners() {
        // 接收初始状态
        this.socket.on('initial_status', (data) => {
            console.log('初始状态:', data);
            setTimeout(() => {
                this.updateConnectionStatus(data.connectionStatus);
                this.createDeviceButtons(data.deviceStatus);
            }, 500);
        });

        // 连接状态更新
        this.socket.on('connection_status', (data) => {
            this.updateConnectionStatus({ [data.group]: data.connected });
        });

        // 设备状态更新
        this.socket.on('device_status_changed', (data) => {
            this.updateDeviceButton(data.deviceId, data.running);
        });

        // 数据发送日志
        this.socket.on('data_sent', (data) => {
            this.addLogEntry('sent', `设备 ${data.deviceId} 发送数据: ${JSON.stringify(data.data)}`, data.timestamp);
        });

        // 服务器响应
        this.socket.on('server_response', (data) => {
            this.addLogEntry('received', `服务器响应 (${this.getGroupDisplayName(data.group)}): ${data.message}`);
        });

        // 错误处理
        this.socket.on('error', (data) => {
            this.addLogEntry('error', data.message);
        });
    }

    updateConnectionStatus(status) {
        //获取连接状态框的DOM对象
        const container = document.getElementById('connectionStatus');
        //根据连接状态数据创建节点
        Object.entries(status).forEach(([group, connected]) => {
            const groupName = this.getGroupDisplayName(group);
            const elementId = `connection-${group}`;
            // 创建节点
            let element = document.getElementById(elementId);
            if (!element) {
                element = document.createElement('div');
                element.id = elementId;
                element.className = 'connection-item';
                container.appendChild(element);
            }
            // 根据连接状态修改样式
            element.className = `connection-item ${connected ? 'connected' : 'disconnected'}`;
            // 如果是已连接，需要添加断开连接按钮
            element.innerHTML = `
                <div>${groupName}</div>
                <img src="img/${connected?"connect.svg":"disconnect.svg"}"  class="disconnect-icon">
                ${connected ? `<button class="disconnect-btn" data-group="${group}">断开连接</button>` : ''}
            `;

            // 绑定断开连接事件
            if (connected) {
                element.querySelector('.disconnect-btn').addEventListener('click', (e) => {
                    e.stopPropagation();
                    this.showDisconnectConfirm(group, groupName);
                });
            }
        });
    }

    createDeviceButtons(deviceStatus) {
        // 获取设备操作按钮区域
        const container = document.getElementById('devicesGrid');
        container.innerHTML = '';
        // 循环渲染设备按钮
        Object.entries(deviceStatus).forEach(([deviceId, status]) => {
            const deviceItem = document.createElement('div');
            deviceItem.className = 'device-item';
            // 创建按钮
            const button = document.createElement('button');
            // 设置按钮样式
            button.className = `device-button ${status.running ? 'running' : 'stopped'}`;
            button.innerHTML = `
                <img src="img/${getSVG(deviceId)}${status.running ? '_connect' : '_disconnect'}.svg"/>
                <div class="device-button-inner">
                    <div>${deviceId}. ${status.type}</div>
                    <div class="device-status">${this.getDeviceStatusText(parseInt(deviceId), status.running)}</div>
                </div>
            `;
            // 设置点击事件，当点击时向服务端发送操作指令
            button.addEventListener('click', () => {
                this.toggleDevice(parseInt(deviceId));
            });
            // 设置编辑按钮
            const editButton = document.createElement('button');
            editButton.className = 'edit-btn';
            editButton.innerHTML = '编辑';
            editButton.addEventListener('click', () => {
                this.showConfigModal(parseInt(deviceId), status.type);
            });
            // 添加按钮到设备项
            deviceItem.appendChild(button);
            deviceItem.appendChild(editButton);
            container.appendChild(deviceItem);
        });
    }

    updateDeviceButton(deviceId, running) {
        const buttons = document.querySelectorAll('.device-button');
        buttons.forEach(button => {
            if (button.textContent.includes(`${deviceId}.`)) {
                button.className = `device-button ${running ? 'running' : 'stopped'}`;
                button.querySelector('img').src = `img/${getSVG(deviceId)}${running ? '_connect' : '_disconnect'}.svg`;
                const statusElement = button.querySelector('.device-status');
                if (statusElement) {
                    statusElement.textContent = this.getDeviceStatusText(deviceId, running);
                }
            }
        });
    }

    getDeviceStatusText(deviceId, running) {
        if (deviceId === 2 || deviceId === 4) {
            return running ? `运行中，点击停止` : `已停止，点击启动`;
        } else if (deviceId === 8) {
            return running ? `已连接，点击断开` : `未连接，点击连接`;
        } else {
            return running ? `数据已发送` : `点击发送数据`;
        }
    }

    getGroupDisplayName(groupKey) {
        const groupNames = {
            'tower_crane': '塔吊设备',
            'elevator': '升降机设备',
            'high_formwork': '高支模设备',
            'deep_foundation': '深基坑设备',
            'environment': '环境监测设备',
            'sprinkler': '喷淋设备'
        };
        return groupNames[groupKey] || groupKey;
    }

    toggleDevice(deviceId) {
        this.socket.emit('toggle_device', { deviceId });
        this.addLogEntry('info', `操作设备 ${deviceId}`);
    }

    showDisconnectConfirm(group, groupName) {
        this.pendingDisconnectGroup = group;
        document.getElementById('confirmMessage').textContent = `确定要断开 ${groupName} 的连接吗？`;
        document.getElementById('confirmModal').style.display = 'block';
    }

    confirmDisconnect() {
        // 先判断当前是否选中设备组
        if (this.pendingDisconnectGroup) {
            // 向着服务器发送断开连接请求
            this.socket.emit('disconnect_group', { group: this.pendingDisconnectGroup });
            // 在日志中添加一条日志信息，该功能可后续实现
            this.addLogEntry('info', `断开连接: ${this.getGroupDisplayName(this.pendingDisconnectGroup)}`);
            //设置当前选中的设备为空
            this.pendingDisconnectGroup = null;
        }
        // 关闭弹窗
        this.closeModals();
    }

    showConfigModal(deviceId, deviceType) {
        this.currentEditingDevice = deviceId;
        document.getElementById('modalTitle').textContent = `${deviceId}. ${deviceType} - 数据配置`;

        const configForm = document.getElementById('configForm');
        configForm.innerHTML = this.generateConfigForm(deviceId);
        const modalSidebar = document.getElementById('modalSidebar');
        modalSidebar.innerHTML = null
        if (deviceId == 1 || deviceId == 2) {

            const h3Element = document.createElement('h3');
            h3Element.textContent = '塔吊3D模型展示';
            h3Element.classList.add('config-section-title');
            h3Element.style.textAlign = 'center'; // 核心：水平居中

            modalSidebar.appendChild(h3Element);
            this.showTC = true
            // 调整渲染器尺寸以适应模态框
            this.renderer.setSize(550, 500);
            modalSidebar.appendChild(this.renderer.domElement)
            this.animate()
            //当塔吊作业配置弹窗打开时
            if(deviceId == 1){
                // 获取塔吊数据，获取各个参数配置的平均值
                const config  = this.deviceConfig.towerCraneWork
                this.liftingPointHeightAvg = (config.liftingPointHeight.max + config.liftingPointHeight.min)/2
                this.liftingPointHeightUnloadAvg = (config.liftingPointHeightUnload.max + config.liftingPointHeightUnload.min)/2
                this.liftingPointRadiusAvg = (config.liftingPointRadius.max + config.liftingPointRadius.min)/2
                this.liftingPointRadiusUnloadAvg = (config.liftingPointRadiusUnload.max + config.liftingPointRadiusUnload.min)/2
                this.startAngleAvg = (config.startAngle.max + config.startAngle.min)/2
                this.endAngleAvg = (config.endAngle.max + config.endAngle.min)/2
                // 设置当前帧为0，即从动画开始播放
                this.animationFrame = 0
            }
            // 当塔吊实时数据弹窗打开时
            else if(deviceId == 2){ 
                console.log(this.deviceConfig.towerCraneRealTime)
                // 获取塔吊数据
                const config  = this.deviceConfig.towerCraneRealTime
                this.liftingPointHeightUnloadAvg = (config.height.max + config.height.min)/2
                this.liftingPointRadiusUnloadAvg = (config.amplitude.max + config.amplitude.min)/2
                this.endAngleAvg = (config.rotation.max + config.rotation.min)/2
                // 设置播放帧为最后一帧，仅渲染一帧画面
                this.animationFrame = 600
            }
        }


        document.getElementById('configModal').style.display = 'block';
    }

    generateConfigForm(deviceId) {
        // 根据id获取是哪个设备配置
        const configKey = this.getConfigKey(deviceId);
        if (!configKey || !this.deviceConfig[configKey]) {
            return '<p>该设备暂无配置选项</p>';
        }
        const config = this.deviceConfig[configKey];
        // 表单头添加
        let html = '<div class="config-form">';
        // 表达基础内容添加，所有的设备都一样
        // 添加基本信息部分
        html += `
            <div class="config-section">
                <div class="config-section-title">基本信息</div>
                <div class="config-group double-width">
                    <label>设备编码 (code)</label>
                    <div class="config-inputs full-width">
                        <input type="text" id="config_code" placeholder="设备编码" value="${config.code || ''}">
                    </div>
                </div>
                <div class="config-group">
                    <label>设备ID (id)</label>
                    <div class="config-inputs full-width">
                        <input type="text" id="config_id" placeholder="设备ID" value="${config.id || ''}">
                    </div>
                </div>
            </div>
        `;

        // 根据config抽取出可配置的参数
        const hasParameters = Object.keys(config).some(key =>
            key !== 'code' && key !== 'id' && typeof config[key] === 'object' && config[key].min !== undefined
        );
        // 渲染出各个设备不同的配置参数
        if (hasParameters) {
            html += `
                <div class="config-section">
                    <div class="config-section-title">参数范围配置</div>
            `;

            Object.entries(config).forEach(([key, value]) => {
                if (key !== 'code' && key !== 'id' && typeof value === 'object' && value.min !== undefined) {
                    html += `
                        <div class="config-group">
                            <label>${this.getParameterDisplayName(key)}</label>
                            <div class="config-inputs">
                                <div class="input-group">
                                    <label>最小值</label>
                                    <input type="number" id="min_${key}" placeholder="最小值" value="${value.min}" step="any">
                                </div>
                                <div class="input-group">
                                    <label>最大值</label>
                                    <input type="number" id="max_${key}" placeholder="最大值" value="${value.max}" step="any">
                                </div>
                            </div>
                        </div>
                    `;
                }
            });

            html += '</div>';
        }

        html += '</div>';
        return html;
    }
    // 动画循环
    animate = () => {
        //当播放状态为True时才运行动画
        if (this.showTC) {
            requestAnimationFrame(this.animate);
        }
        //600帧为结束帧，大于结束帧则不再播放
        if (this.animationFrame <= 600) {
            //计算当前帧数的角度、塔车高度、塔车半径
            let targetAngle = this.startAngleAvg + this.animationFrame * ((this.endAngleAvg - this.startAngleAvg) / 600);
            let targetPointRadius = this.liftingPointRadiusAvg + this.animationFrame * ((this.liftingPointRadiusUnloadAvg - this.liftingPointRadiusAvg) / 600);
            let targetPointHeight = this.liftingPointHeightAvg + this.animationFrame * ((this.liftingPointHeightUnloadAvg - this.liftingPointHeightAvg) / 600);
            //更新塔车旋转角度、塔车位置,该方法可参考上一任务的代码
            this.updateRotationAngle(degreesToRadians(targetAngle))
            //更新塔车位置，同时传入半径和吊钩高度
            this.updateTrolleyPosition(mapTrolleyPosition(targetPointRadius), mapHookHeight(targetPointHeight))
            //播放下一帧
            this.animationFrame++;
        }



        this.controls.update();//更新控制器，如果部在循环中调用，则无法实现阻尼效果
        this.renderer.render(this.scene, this.camera);
    }
    getConfigKey(deviceId) {
        const configMap = {
            1: 'towerCraneWork',
            2: 'towerCraneRealTime',
            3: 'elevatorWork',
            4: 'elevatorRealTime',
            5: 'highFormwork',
            6: 'deepFoundation',
            7: 'environment',
            8: 'sprinkler'
        };
        return configMap[deviceId];
    }

    getParameterDisplayName(key) {
        const names = {
            liftingPointHeight: "起吊高度",
            liftingPointHeightUnload: "卸吊高度",
            liftingPointRadius: "起吊半径",
            liftingPointRadiusUnload: "卸吊半径",
            minHeight: '最小高度',
            maxPercent: '最大力矩百分比',
            maxRadius: '最大半径',
            startAngle: '起始角度',
            maxHeight: '最大高度',
            maxWindSpeed: '最大风速',
            endAngle: '结束角度',
            weight: '重量',
            minRadius: '最小半径',
            rotation: '旋转角度',
            moment: '力矩',
            amplitude: '幅度',
            windSpeed: '风速',
            obliquity: '倾斜度',
            height: '高度',
            angleY: 'Y轴角度',
            endFloor: '结束楼层',
            speed: '速度',
            startHeight: '起始高度',
            endHeight: '结束高度',
            angle: '角度',
            startFloor: '起始楼层',
            numberOfPeople: '人数',
            wind: '风力',
            weightPercent: '重量百分比',
            avgSpeed: '平均速度',
            xAngle: 'X轴角度',
            yAngle: 'Y轴角度',
            pressure: '压力',
            batteryLevel: '电池电量',
            settlement: '沉降',
            strain: '应变',
            settlementRate: '沉降率',
            horizontalDisplacement: '水平位移',
            earthPressure: '土压力',
            waterLevel: '水位',
            temp: '温度',
            pm10: 'PM10',
            pm25: 'PM2.5',
            airPres: '气压',
            tsp: '总悬浮颗粒物',
            noise: '噪音',
            humi: '湿度',
            status: '状态'
        };
        return names[key] || key;
    }

    async saveDeviceConfig() {
        if (!this.currentEditingDevice) return;

        const configKey = this.getConfigKey(this.currentEditingDevice);
        if (!configKey) return;

        const config = { ...this.deviceConfig[configKey] };
        let hasChanges = false;

        // 处理code和id
        const codeInput = document.getElementById('config_code');
        const idInput = document.getElementById('config_id');

        if (codeInput && codeInput.value !== config.code) {
            config.code = codeInput.value;
            hasChanges = true;
        }

        if (idInput) {
            // 处理id可能是数字或字符串
            const newId = isNaN(idInput.value) ? idInput.value : Number(idInput.value);
            if (newId !== config.id) {
                config.id = newId;
                hasChanges = true;
            }
        }

        // 处理其他参数
        Object.keys(config).forEach(key => {
            if (key !== 'code' && key !== 'id' && typeof config[key] === 'object') {
                const minInput = document.getElementById(`min_${key}`);
                const maxInput = document.getElementById(`max_${key}`);

                if (minInput && maxInput) {
                    const newMin = parseFloat(minInput.value);
                    const newMax = parseFloat(maxInput.value);

                    if (!isNaN(newMin) && !isNaN(newMax) &&
                        (newMin !== config[key].min || newMax !== config[key].max)) {
                        config[key] = { min: newMin, max: newMax };
                        hasChanges = true;
                    }
                }
            }
        });

        if (hasChanges) {
            this.deviceConfig[configKey] = config;

            try {
                const response = await fetch('/api/config', {
                    method: 'POST',
                    headers: {
                        'Content-Type': 'application/json',
                    },
                    body: JSON.stringify(this.deviceConfig),
                });

                const result = await response.json();
                if (result.success) {
                    this.addLogEntry('success', `设备 ${this.currentEditingDevice} 配置已保存`);
                    this.closeModals();
                } else {
                    this.addLogEntry('error', '保存配置失败');
                }
            } catch (error) {
                this.addLogEntry('error', '保存配置时发生错误');
            }
        } else {
            this.closeModals();
        }
    }

    closeModals() {
        document.querySelectorAll('.modal').forEach(modal => {
            modal.style.display = 'none';
        });
        this.showTC = false;
        this.currentEditingDevice = null;
        this.pendingDisconnectGroup = null;
    }

    addLogEntry(type, message, timestamp = new Date().toISOString()) {
        //获取日志框
        const logContainer = document.getElementById('logContent');
        // 添加一个日志节点
        const logEntry = document.createElement('div');
        // 设置日志class样式
        logEntry.className = `log-entry ${type} show`;
        // 设置日志节点显示内容
        const time = new Date(timestamp).toLocaleTimeString();
        logEntry.innerHTML = `
            <span class="timestamp">[${time}]</span>
            <span class="message">${message}</span>
        `;
        // 在日志框中添加日志节点
        logContainer.appendChild(logEntry);
        // 如果设置自动滚动，则滚动到最底部
        if (this.autoScroll) {
            logContainer.scrollTop = logContainer.scrollHeight;
        }

        this.filterLogs(); // 应用当前筛选
    }

    filterLogs() {
        const logEntries = document.querySelectorAll('.log-entry');
        logEntries.forEach(entry => {
            const isSent = entry.classList.contains('sent');
            const isReceived = entry.classList.contains('received');
            const isError = entry.classList.contains('error');
            const isInfo = entry.classList.contains('info');

            let shouldShow = false;

            switch (this.logFilter) {
                case 'all':
                    shouldShow = true;
                    break;
                case 'sent':
                    shouldShow = isSent || isInfo;
                    break;
                case 'received':
                    shouldShow = isReceived || isError;
                    break;
            }

            if (shouldShow) {
                entry.classList.add('show');
            } else {
                entry.classList.remove('show');
            }
        });
    }
}
// 递归查找部件
function findNestedPart(node, targetName, callback) {
    if (node.name === targetName) {
        callback(node);
        return true;
    }
    for (let child of node.children) {
        if (findNestedPart(child, targetName, callback)) return true;
    }
    return false;
}

// 初始化应用
document.addEventListener('DOMContentLoaded', () => {
    new TCPSimulator();
});