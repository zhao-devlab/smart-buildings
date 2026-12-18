<template>
  <div ref="host" class="structure3d-host">
    <img v-if="failed" :src="fallbackImage" alt="监测场景" class="structure3d-fallback" />
    <div class="structure3d-title">
      <span class="structure3d-live-dot"></span>
      <span>3D 实时模型</span>
      <span class="structure3d-asset">{{ assetName || '监测设备' }}</span>
      <span class="structure3d-code">{{ assetCode || '--' }}</span>
    </div>
    <div class="structure3d-toolbar">
      <button type="button" @click.stop="toggleAutoRotate">{{ autoRotate ? '暂停旋转' : '自动旋转' }}</button>
      <button type="button" @click.stop="resetView">重置视角</button>
      <button type="button" @click.stop="toggleFullscreen">全屏</button>
    </div>
    <div v-if="failed" class="structure3d-error">3D 初始化失败，已切换为二维示意图</div>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import { CSS2DObject, CSS2DRenderer } from 'three/examples/jsm/renderers/CSS2DRenderer.js'

const props = defineProps({
  kind: { type: String, default: 'hf' },
  assetId: { type: [Number, String], default: null },
  assetName: { type: String, default: '' },
  assetCode: { type: String, default: '' },
  points: { type: Array, default: () => [] },
  fallbackImage: { type: String, default: '' }
})

const host = ref(null)
const failed = ref(false)
const ready = ref(false)
const autoRotate = ref(true)

let scene
let camera
let renderer
let labelRenderer
let controls
let modelGroup
let animationId = 0
let resizeObserver = null
let dimensions = {}
let materials = {}
let visualMeshes = []
let fitMeshes = []
let labels = new Map()

function init() {
  if (!host.value) return
  try {
    const probe = document.createElement('canvas')
    const gl = probe.getContext('webgl2') || probe.getContext('webgl') || probe.getContext('experimental-webgl')
    if (!gl) throw new Error('WebGL not supported')

    scene = new THREE.Scene()
    scene.background = new THREE.Color(0xf8fafc)

    camera = new THREE.PerspectiveCamera(45, 1, 0.1, 2000)
    camera.position.set(16, 13, 20)

    renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' })
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
    renderer.outputColorSpace = THREE.SRGBColorSpace
    renderer.domElement.className = 'structure3d-canvas'
    host.value.appendChild(renderer.domElement)

    labelRenderer = new CSS2DRenderer()
    labelRenderer.domElement.className = 'structure3d-labels'
    host.value.appendChild(labelRenderer.domElement)

    controls = new OrbitControls(camera, renderer.domElement)
    controls.enableDamping = true
    controls.dampingFactor = 0.08
    controls.autoRotate = autoRotate.value
    controls.autoRotateSpeed = 0.8
    controls.minDistance = 5
    controls.maxDistance = 90
    controls.maxPolarAngle = Math.PI / 2.05

    scene.add(new THREE.AmbientLight(0xffffff, 0.75))
    const hemi = new THREE.HemisphereLight(0xffffff, 0x94a3b8, 0.65)
    scene.add(hemi)
    const keyLight = new THREE.DirectionalLight(0xffffff, 1.25)
    keyLight.position.set(14, 22, 12)
    scene.add(keyLight)
    const fillLight = new THREE.DirectionalLight(0x93c5fd, 0.45)
    fillLight.position.set(-12, 8, -10)
    scene.add(fillLight)

    materials = {
      normal: new THREE.MeshStandardMaterial({ color: 0x4169e1, metalness: 0.2, roughness: 0.8 }),
      warning: new THREE.MeshStandardMaterial({ color: 0xffd700, metalness: 0.2, roughness: 0.75 }),
      danger: new THREE.MeshStandardMaterial({ color: 0xff4500, metalness: 0.2, roughness: 0.7 }),
      deck: new THREE.MeshStandardMaterial({ color: 0x40e0d0, metalness: 0.1, roughness: 0.9, transparent: true, opacity: 0.42 }),
      ground: new THREE.MeshStandardMaterial({ color: 0x8fbc8f, transparent: true, opacity: 0.42, side: THREE.DoubleSide }),
      bottom: new THREE.MeshStandardMaterial({ color: 0x94a3b8, roughness: 0.95 }),
      steel: new THREE.MeshStandardMaterial({ color: 0x64748b, metalness: 0.45, roughness: 0.6 }),
      edge: new THREE.LineBasicMaterial({ color: 0x94a3b8, transparent: true, opacity: 0.55 })
    }

    modelGroup = new THREE.Group()
    scene.add(modelGroup)

    resize()
    buildModel()
    resetView()
    updateVisuals()
    resizeObserver = new ResizeObserver(resize)
    resizeObserver.observe(host.value)
    ready.value = true
    animate()
  } catch (e) {
    console.error('3D scene init failed', e)
    failed.value = true
    cleanup()
  }
}

function animate() {
  animationId = requestAnimationFrame(animate)
  if (controls) controls.update()
  if (renderer && camera && scene) {
    renderer.render(scene, camera)
    labelRenderer.render(scene, camera)
  }
}

function resize() {
  if (!host.value || !renderer || !camera) return
  const width = Math.max(host.value.clientWidth, 320)
  const height = Math.max(host.value.clientHeight, 360)
  camera.aspect = width / height
  camera.updateProjectionMatrix()
  renderer.setSize(width, height, false)
  labelRenderer.setSize(width, height)
}

function clearModel() {
  if (!modelGroup) return
  while (modelGroup.children.length) {
    const child = modelGroup.children[0]
    modelGroup.remove(child)
    disposeObject(child)
  }
  labels.forEach((item) => item.element.remove())
  labels.clear()
  visualMeshes = []
  fitMeshes = []
}

function disposeObject(object) {
  object.traverse((child) => {
    if (child.geometry) child.geometry.dispose()
    if (child.material && child.material !== materials.normal && child.material !== materials.warning
      && child.material !== materials.danger && child.material !== materials.deck
      && child.material !== materials.ground && child.material !== materials.bottom
      && child.material !== materials.steel && child.material !== materials.edge) {
      child.material.dispose()
    }
    if (child.element) child.element.remove()
  })
}

function buildModel() {
  clearModel()
  dimensions = props.kind === 'hf' ? hfDimensions() : dfpDimensions()
  if (props.kind === 'hf') buildHighFormwork()
  else buildDeepFoundation()
}

function hfDimensions() {
  const small = String(props.assetId) === '376'
  return {
    columns: small ? 6 : 8,
    height: small ? 5.2 : 6.5,
    spacing: small ? 2.0 : 2.2
  }
}

function dfpDimensions() {
  const small = String(props.assetId) === '377'
  return {
    length: small ? 14 : 18,
    width: small ? 10 : 12,
    depth: small ? 5 : 6,
    supportLevels: small ? 2 : 3
  }
}

function buildHighFormwork() {
  const { columns, height, spacing } = dimensions
  const total = (columns - 1) * spacing
  const half = total / 2
  const structuralPoints = structural()
  const worst = worstStatus(structuralPoints)

  const ground = new THREE.Mesh(new THREE.PlaneGeometry(total + 6, total + 6), materials.ground)
  ground.rotation.x = -Math.PI / 2
  ground.position.y = -0.06
  ground.userData.noStatus = true
  modelGroup.add(ground)

  const grid = new THREE.GridHelper(total + 6, 16, 0xcbd5e1, 0xe2e8f0)
  grid.position.y = 0
  grid.userData.noStatus = true
  modelGroup.add(grid)

  const columnGeometry = new THREE.CylinderGeometry(0.15, 0.18, height, 10)
  let index = 0
  for (let i = 0; i < columns; i += 1) {
    for (let j = 0; j < columns; j += 1) {
      const point = structuralPoints.length ? structuralPoints[index % structuralPoints.length] : null
      const material = point ? materialFor(statusOf(point)) : materialFor(worst)
      const mesh = new THREE.Mesh(columnGeometry.clone(), material)
      mesh.position.set((i - (columns - 1) / 2) * spacing, height / 2, (j - (columns - 1) / 2) * spacing)
      mesh.userData.pointCode = point ? codeOf(point) : null
      modelGroup.add(mesh)
      visualMeshes.push(mesh)
      fitMeshes.push(mesh)
      index += 1
    }
  }

  const beamLength = total
  const levels = [height * 0.25, height * 0.5, height]
  const beamMaterial = materialFor(worst)
  for (const y of levels) {
    for (let j = 0; j < columns; j += 1) {
      const z = (j - (columns - 1) / 2) * spacing
      addStatusMesh(new THREE.BoxGeometry(beamLength, 0.2, 0.2), beamMaterial, 0, y, z)
    }
    for (let i = 0; i < columns; i += 1) {
      const x = (i - (columns - 1) / 2) * spacing
      addStatusMesh(new THREE.BoxGeometry(0.2, 0.2, beamLength), beamMaterial, x, y, 0)
    }
  }

  const deck = new THREE.Mesh(new THREE.BoxGeometry(total + 0.5, 0.08, total + 0.5), materials.deck)
  deck.position.y = height + 0.08
  deck.userData.noStatus = true
  modelGroup.add(deck)
  fitMeshes.push(deck)
  addEdges(deck)

  addLabels(props.points || [], (point, index) => hfLabelPosition(point, index, half, height))
}

function buildDeepFoundation() {
  const { length, width, depth, supportLevels } = dimensions
  const halfL = length / 2
  const halfW = width / 2
  const allPoints = props.points || []
  const structuralPoints = allPoints
  const worst = worstStatus(structuralPoints)

  // 地面只铺在基坑四周，中间留出坑口，避免整块平面盖住基坑内部
  addGroundStrip(length + 4, 2, 0, halfW + 1)
  addGroundStrip(length + 4, 2, 0, -halfW - 1)
  addGroundStrip(2, width, halfL + 1, 0)
  addGroundStrip(2, width, -halfL - 1, 0)

  const bottom = new THREE.Mesh(new THREE.PlaneGeometry(length, width), materials.bottom)
  bottom.rotation.x = -Math.PI / 2
  bottom.position.y = -depth
  bottom.userData.noStatus = true
  modelGroup.add(bottom)

  const wallThickness = 0.22
  const pointByCode = mapPoints(allPoints)
  const wallDefinitions = [
    { geometry: new THREE.BoxGeometry(length, depth, wallThickness), position: [0, -depth / 2, halfW], code: 'CJ' },
    { geometry: new THREE.BoxGeometry(length, depth, wallThickness), position: [0, -depth / 2, -halfW], code: 'WL' },
    { geometry: new THREE.BoxGeometry(wallThickness, depth, width), position: [-halfL, -depth / 2, 0], code: 'YBLL' },
    { geometry: new THREE.BoxGeometry(wallThickness, depth, width), position: [halfL, -depth / 2, 0], code: 'TSYL' }
  ]
  for (const wall of wallDefinitions) {
    const point = pointByCode.get(wall.code) || null
    const mesh = new THREE.Mesh(wall.geometry, materialFor(point ? statusOf(point) : worst))
    mesh.position.set(...wall.position)
    mesh.userData.pointCode = point ? codeOf(point) : null
    modelGroup.add(mesh)
    visualMeshes.push(mesh)
    addEdges(mesh)
  }

  // 坑底边界
  const border = new THREE.LineSegments(
    new THREE.EdgesGeometry(new THREE.BoxGeometry(length, 0.02, width)),
    materials.edge
  )
  border.position.y = -depth + 0.01
  border.userData.noStatus = true
  modelGroup.add(border)

  // 多层水平钢支撑，横向与纵向交叉；支撑保持钢构灰色，状态由围护墙和标签表达
  const supportMaterial = materials.steel
  for (let level = 1; level <= supportLevels; level += 1) {
    const y = -depth + (depth / (supportLevels + 1)) * level
    for (let z = -halfW + 1.5; z < halfW; z += 3.6) {
      addStatusMesh(new THREE.BoxGeometry(length - 0.8, 0.16, 0.16), supportMaterial, 0, y, z)
    }
    for (let x = -halfL + 1.5; x < halfL; x += 3.6) {
      addStatusMesh(new THREE.BoxGeometry(0.16, 0.16, width - 0.8), supportMaterial, x, y, 0)
    }
  }

  addLabels(structuralPoints, (point, index) => dfpLabelPosition(point, index, halfL, halfW, depth))
}

function addGroundStrip(width, depth, x, z) {
  const strip = new THREE.Mesh(new THREE.PlaneGeometry(width, depth), materials.ground)
  strip.rotation.x = -Math.PI / 2
  strip.position.set(x, 0.02, z)
  strip.userData.noStatus = true
  modelGroup.add(strip)
}

function addStatusMesh(geometry, material, x, y, z) {
  const mesh = new THREE.Mesh(geometry, material)
  mesh.position.set(x, y, z)
  modelGroup.add(mesh)
  visualMeshes.push(mesh)
  fitMeshes.push(mesh)
  return mesh
}

function addEdges(mesh) {
  const edges = new THREE.LineSegments(new THREE.EdgesGeometry(mesh.geometry), materials.edge)
  edges.userData.noStatus = true
  mesh.add(edges)
}

function addLabels(points, positionFn) {
  for (let index = 0; index < points.length; index += 1) {
    const point = points[index]
    const element = document.createElement('div')
    element.className = `structure-label status-${statusOf(point)}`
    const dot = document.createElement('span')
    dot.className = 'structure-dot'
    const name = document.createElement('span')
    name.className = 'structure-name'
    name.textContent = point.pointName || point.pointCode || '监测点'
    const value = document.createElement('span')
    value.className = 'structure-value'
    element.append(dot, name, value)
    const label = new CSS2DObject(element)
    const pos = positionFn(point, index)
    label.position.set(pos.x, pos.y, pos.z)
    modelGroup.add(label)
    labels.set(codeOf(point), { element, dot, value })
  }
}

function hfLabelPosition(point, index, half, height) {
  const code = codeOf(point)
  if (code.includes('CJ')) return { x: 0, y: height + 0.55, z: 0 }
  if (/_X$/.test(code)) return { x: -half * 0.8, y: height * 0.55, z: -half * 0.8 }
  if (/_Y$/.test(code)) return { x: half * 0.8, y: height * 0.55, z: half * 0.8 }
  if (code.includes('YL')) return { x: half * 0.65, y: height * 0.32, z: -half * 0.65 }
  if (code.includes('DL')) return { x: -half * 0.65, y: height * 0.8, z: half * 0.65 }
  const angle = (index / Math.max(props.points.length, 1)) * Math.PI * 2
  return { x: Math.cos(angle) * half * 0.7, y: height + 0.4, z: Math.sin(angle) * half * 0.7 }
}

function dfpLabelPosition(point, index, halfL, halfW, depth) {
  const code = codeOf(point)
  if (code.includes('YBLL')) return { x: -halfL, y: 0.45, z: 0 }
  if (code.includes('TSYL')) return { x: halfL, y: 0.45, z: 0 }
  if (code.includes('CJL')) return { x: -halfL * 0.45, y: 0.45, z: -halfW * 0.8 }
  if (code.includes('CJ')) return { x: 0, y: 0.45, z: halfW * 0.9 }
  if (code.includes('WL')) return { x: halfL * 0.78, y: 0.45, z: -halfW * 0.35 }
  if (/_X$/.test(code)) return { x: -halfL * 0.55, y: 0.45, z: -halfW * 0.82 }
  if (/_Y$/.test(code)) return { x: halfL * 0.55, y: 0.45, z: -halfW * 0.82 }
  const angle = (index / Math.max(props.points.length, 1)) * Math.PI * 2
  return { x: Math.cos(angle) * halfL, y: 0.4, z: Math.sin(angle) * halfW }
}

function updateVisuals() {
  if (!ready.value || !modelGroup) return
  const points = props.points || []
  const pointMap = mapPoints(points)
  const worst = worstStatus(structural())
  for (const mesh of visualMeshes) {
    if (mesh.userData.noStatus) continue
    const point = mesh.userData.pointCode ? pointMap.get(mesh.userData.pointCode) : null
    mesh.material = materialFor(point ? statusOf(point) : worst)
  }
  for (const point of points) {
    const item = labels.get(codeOf(point))
    if (!item) continue
    const status = statusOf(point)
    item.element.className = `structure-label status-${status}`
    item.dot.className = `structure-dot status-${status}`
    item.value.textContent = `${formatValue(point.latestValue)}${point.unit ? ` ${point.unit}` : ''}`
  }
}

function structural() {
  return (props.points || []).filter((point) => !codeOf(point).endsWith('_DL'))
}

function mapPoints(points) {
  const map = new Map()
  for (const point of points) map.set(codeOf(point), point)
  return map
}

function codeOf(point) {
  return String(point?.pointCode || point?.code || '').toUpperCase()
}

function statusOf(point) {
  if (!point || point.latestValue === null || point.latestValue === undefined || point.latestValue === '') {
    return 'normal'
  }
  const value = Number(point.latestValue)
  if (!Number.isFinite(value)) return 'normal'
  const code = codeOf(point)
  if (code.endsWith('_DL')) {
    if (value < 10) return 'danger'
    if (value < 20) return 'warning'
    return 'normal'
  }
  if (point.alarmUpper !== null && point.alarmUpper !== undefined && value > Number(point.alarmUpper)) return 'danger'
  if (point.alarmLower !== null && point.alarmLower !== undefined && value < Number(point.alarmLower)) return 'danger'
  if (point.warnUpper !== null && point.warnUpper !== undefined && value > Number(point.warnUpper)) return 'warning'
  if (point.warnLower !== null && point.warnLower !== undefined && value < Number(point.warnLower)) return 'warning'
  return 'normal'
}

function worstStatus(points) {
  let result = 'normal'
  for (const point of points || []) {
    const status = statusOf(point)
    if (status === 'danger') return 'danger'
    if (status === 'warning') result = 'warning'
  }
  return result
}

function materialFor(status) {
  if (status === 'danger') return materials.danger
  if (status === 'warning') return materials.warning
  return materials.normal
}

function formatValue(value) {
  if (value === null || value === undefined || value === '') return '--'
  const number = Number(value)
  return Number.isFinite(number) ? String(Number(number.toFixed(2))) : String(value)
}

function resetView() {
  if (!camera || !controls) return
  const box = new THREE.Box3()
  for (const mesh of fitMeshes) box.expandByObject(mesh)
  if (box.isEmpty()) return
  const size = box.getSize(new THREE.Vector3())
  const center = box.getCenter(new THREE.Vector3())
  const maxSize = Math.max(size.x, size.y, size.z, 1)
  const fitHeightDistance = (maxSize / 2) / Math.tan((camera.fov * Math.PI) / 360)
  const fitWidthDistance = fitHeightDistance / Math.max(camera.aspect, 0.5)
  const distance = Math.max(fitHeightDistance, fitWidthDistance) * 2.0
  const direction = new THREE.Vector3(1, 0.95, 1.15).normalize()
  camera.position.copy(center.clone().add(direction.multiplyScalar(distance)))
  camera.near = Math.max(0.1, distance / 100)
  camera.far = Math.max(500, distance * 10)
  camera.updateProjectionMatrix()
  controls.target.copy(center)
  controls.update()
}

function toggleAutoRotate() {
  autoRotate.value = !autoRotate.value
  if (controls) controls.autoRotate = autoRotate.value
}

async function toggleFullscreen() {
  if (!host.value) return
  try {
    if (document.fullscreenElement) await document.exitFullscreen()
    else await host.value.requestFullscreen()
  } catch (e) {
    // 浏览器不允许全屏时忽略
  }
}

function cleanup() {
  if (animationId) cancelAnimationFrame(animationId)
  animationId = 0
  if (resizeObserver) resizeObserver.disconnect()
  resizeObserver = null
  if (controls) controls.dispose()
  if (renderer) renderer.dispose()
  if (renderer?.domElement) renderer.domElement.remove()
  if (labelRenderer?.domElement) labelRenderer.domElement.remove()
  if (scene) {
    scene.traverse((object) => {
      if (object.geometry) object.geometry.dispose()
    })
  }
  Object.values(materials || {}).forEach((material) => material?.dispose?.())
  materials = {}
  visualMeshes = []
  labels.forEach((item) => item.element.remove())
  labels.clear()
}

watch(
  () => [props.kind, props.assetId],
  () => {
    if (!ready.value) return
    buildModel()
    resetView()
    updateVisuals()
  }
)

watch(
  () => props.points,
  () => {
    if (!ready.value) return
    // 首次数据到达或切换到不同设备时，重建标签和立柱映射
    if (!labelsMatch()) {
      buildModel()
      resetView()
    }
    updateVisuals()
  },
  { deep: true }
)

function labelsMatch() {
  const codes = new Set((props.points || []).map((point) => codeOf(point)))
  if (codes.size !== labels.size) return false
  for (const code of codes) {
    if (!labels.has(code)) return false
  }
  return true
}

onMounted(async () => {
  await nextTick()
  init()
})

onBeforeUnmount(cleanup)
</script>

<style>
.structure3d-host {
  position: relative;
  width: 100%;
  height: clamp(400px, calc(100vh - 280px), 520px);
  min-height: 400px;
  overflow: hidden;
  border-radius: 0.5rem;
  background: #f8fafc;
}

.structure3d-canvas,
.structure3d-labels {
  position: absolute;
  inset: 0;
}

.structure3d-labels {
  pointer-events: none;
  overflow: hidden;
}

.structure3d-fallback {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.structure3d-title {
  position: absolute;
  top: 12px;
  left: 14px;
  z-index: 3;
  display: flex;
  align-items: center;
  gap: 7px;
  border: 1px solid rgba(148, 163, 184, 0.35);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.88);
  padding: 6px 11px;
  color: #475569;
  font-size: 11px;
  box-shadow: 0 3px 12px rgba(15, 23, 42, 0.08);
}

.structure3d-live-dot {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  background: #22c55e;
  box-shadow: 0 0 0 3px rgba(34, 197, 94, 0.16);
}

.structure3d-asset {
  color: #1e293b;
  font-weight: 600;
}

.structure3d-code {
  color: #94a3b8;
}

.structure3d-toolbar {
  position: absolute;
  top: 12px;
  right: 14px;
  z-index: 3;
  display: flex;
  gap: 6px;
}

.structure3d-toolbar button {
  border: 1px solid rgba(148, 163, 184, 0.4);
  border-radius: 7px;
  background: rgba(255, 255, 255, 0.9);
  padding: 5px 9px;
  color: #475569;
  font-size: 11px;
  cursor: pointer;
  transition: 0.2s;
}

.structure3d-toolbar button:hover {
  border-color: #3b82f6;
  color: #2563eb;
}

.structure3d-error {
  position: absolute;
  bottom: 14px;
  left: 50%;
  z-index: 3;
  transform: translateX(-50%);
  border-radius: 6px;
  background: rgba(15, 23, 42, 0.78);
  padding: 5px 10px;
  color: #fff;
  font-size: 11px;
  white-space: nowrap;
}

.structure-label {
  display: flex;
  align-items: center;
  gap: 4px;
  border: 1px solid rgba(148, 163, 184, 0.45);
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.92);
  padding: 3px 6px;
  color: #475569;
  font-size: 10px;
  line-height: 1.2;
  white-space: nowrap;
  box-shadow: 0 3px 10px rgba(15, 23, 42, 0.12);
}

.structure-label .structure-name {
  max-width: 68px;
  overflow: hidden;
  text-overflow: ellipsis;
}

.structure-label .structure-value {
  color: #0f172a;
  font-weight: 600;
}

.structure-dot {
  width: 6px;
  height: 6px;
  flex: 0 0 auto;
  border-radius: 999px;
  background: #4169e1;
}

.structure-dot.status-warning {
  background: #f59e0b;
}

.structure-dot.status-danger {
  background: #ef4444;
}

.structure-label.status-warning {
  border-color: rgba(245, 158, 11, 0.55);
}

.structure-label.status-danger {
  border-color: rgba(239, 68, 68, 0.6);
}
</style>
