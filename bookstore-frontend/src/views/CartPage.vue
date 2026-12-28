<template>
  <div class="cart-page">
    <header class="top-bar">
      <div class="bar-left">
        <button type="button" class="back-btn" @click="goHome">← 返回书架</button>
        <h2>网上书店</h2>
      </div>
      <div class="user-area">
        <span v-if="isAdmin" class="role-badge">管理员模式</span>
        <span class="user-info">欢迎, {{ username }}</span>
        <button type="button" class="logout-btn" @click="handleLogout">退出登录</button>
      </div>
    </header>

    <div class="main-content">
      <aside class="sidebar">
        <div class="menu-item" @click="goMenu('home')">首页</div>
        <div class="menu-item" @click="goMenu('recommend')">推荐</div>
        <div class="menu-item" @click="goMenu('hot')">热门</div>
        <div class="menu-item cart-menu active">
          <span>购物车</span>
          <span v-if="cart.totalQuantity > 0" class="cart-count">{{ badgeText }}</span>
        </div>
        <div class="menu-item" @click="goMenu('history')">历史记录</div>
        <div v-if="isAdmin" class="menu-item" @click="goMenu('statistics')">数据统计</div>
        <div class="menu-item bottom-item" @click="goMenu('mine')">我的</div>
      </aside>

      <main class="content-area">
        <div class="page-heading">
          <div>
            <p class="eyebrow">{{ isAdmin ? '管理员账户' : '个人购物车' }}</p>
            <h3 class="area-title">我的购物车</h3>
            <p class="area-hint">
              {{ isAdmin ? '管理员加入的书籍同样会保存在账号下' : '已经加入的书籍会保存在你的账号下，随时可以回来查看' }}
            </p>
          </div>
          <button
            v-if="!loading && !loadError && cart.items.length > 0"
            type="button"
            class="clear-btn"
            :disabled="clearing || checkoutLoading"
            @click="clearAll"
          >
            {{ clearing ? '清空中...' : '清空购物车' }}
          </button>
        </div>

        <p v-if="actionMsg" class="action-msg" :class="{ error: actionMsgType === 'error' }">
          {{ actionMsg }}
        </p>

        <div v-if="loading" class="state-card">
          <span class="loading-dot"></span>
          正在加载购物车...
        </div>

        <div v-else-if="loadError" class="state-card error-card">
          <p>{{ loadError }}</p>
          <button type="button" class="primary-btn" @click="loadCart">重新加载</button>
        </div>

        <div v-else-if="cart.items.length === 0" class="empty-cart">
          <div class="empty-icon">🛒</div>
          <h4>购物车还是空的</h4>
          <p>去书架上挑几本喜欢的书吧，点击“加入购物车”就会出现在这里。</p>
          <button type="button" class="primary-btn" @click="goHome">去逛逛</button>
        </div>

        <div v-else class="cart-layout">
          <section class="cart-list" aria-label="购物车书籍列表">
            <div class="list-toolbar">
              <label class="select-all-label">
                <input
                  type="checkbox"
                  class="select-checkbox"
                  :checked="allSelected"
                  :indeterminate="isSelectionIndeterminate"
                  :disabled="clearing || checkoutLoading"
                  @change="toggleSelectAll"
                />
                <span>全选</span>
              </label>
              <span class="selection-hint">
                已选 {{ selectedItemCount }} 种 · 共 {{ selectedQuantity }} 件
                <span v-if="hasUnavailableItems" class="unavailable-hint"> · 部分书籍库存不足</span>
              </span>
            </div>

            <article
              v-for="item in cart.items"
              :key="item.bookId"
              class="cart-item"
              :class="{ busy: isLocked(item.bookId) }"
            >
              <input
                type="checkbox"
                class="item-checkbox"
                :checked="isSelected(item.bookId)"
                :disabled="isLocked(item.bookId) || !canCheckoutItem(item)"
                :aria-label="`选择《${item.book.title}》`"
                @change="toggleItemSelection(item.bookId)"
              />

              <button
                type="button"
                class="cart-cover"
                :style="{ background: item.book.coverColor || '#5e81ac' }"
                :title="`查看《${item.book.title}》详情`"
                @click="openBookDetail(item.book)"
              >
                <span>{{ item.book.title }}</span>
              </button>

              <div class="cart-info">
                <div class="item-head">
                  <div>
                    <button type="button" class="item-title" @click="openBookDetail(item.book)">
                      {{ item.book.title }}
                    </button>
                    <p class="item-author">{{ item.book.author }}</p>
                  </div>
                  <button
                    type="button"
                    class="remove-btn"
                    :disabled="isLocked(item.bookId)"
                    @click="removeItem(item)"
                  >
                    移除
                  </button>
                </div>

                <p class="item-intro">{{ item.book.intro || '这本书还没有简介。' }}</p>

                <div class="item-foot">
                  <div class="price-box">
                    <span class="unit-price">单价 {{ formatPrice(item.book.price) }}</span>
                    <span
                      class="stock-note"
                      :class="{ empty: isSoldOut(item), warning: !canCheckoutItem(item) && !isSoldOut(item) }"
                    >
                      {{ cartStockText(item) }}
                    </span>
                    <strong class="subtotal">小计 {{ formatPrice(item.subtotal) }}</strong>
                  </div>

                  <div class="quantity-control" aria-label="购买数量">
                    <span class="quantity-label">数量</span>
                    <button
                      type="button"
                      class="step-btn"
                      aria-label="减少一本"
                      :disabled="isLocked(item.bookId) || isSoldOut(item) || item.quantity <= 1"
                      @click="changeQuantity(item, -1)"
                    >
                      −
                    </button>
                    <span class="quantity-value">{{ item.quantity }}</span>
                    <button
                      type="button"
                      class="step-btn"
                      aria-label="增加一本"
                      :disabled="isLocked(item.bookId) || item.quantity >= maxQuantityFor(item)"
                      @click="changeQuantity(item, 1)"
                    >
                      ＋
                    </button>
                  </div>
                </div>
              </div>
            </article>
          </section>

          <aside class="cart-summary">
            <p class="summary-title">结算明细</p>
            <div class="summary-row">
              <span>已选书籍</span>
              <b>{{ selectedItemCount }} 种</b>
            </div>
            <div class="summary-row">
              <span>已选数量</span>
              <b>{{ selectedQuantity }} 件</b>
            </div>
            <div class="summary-row all-row">
              <span>购物车全部</span>
              <b>{{ cart.totalQuantity }} 件</b>
            </div>
            <div class="summary-total">
              <span>已选金额</span>
              <strong>{{ formatPrice(selectedAmount) }}</strong>
            </div>
            <button
              type="button"
              class="checkout-btn"
              :disabled="checkoutLoading || clearing || selectedItemCount === 0"
              @click="checkoutSelected"
            >
              {{
                checkoutLoading
                  ? '结算中...'
                  : selectedQuantity > 0
                    ? `结算已选（${selectedQuantity} 件）`
                    : '请先选择书籍'
              }}
            </button>
            <button type="button" class="continue-btn" @click="goHome">继续选书</button>
            <p class="summary-tip">结算后，已选书籍会从购物车中移除</p>
          </aside>
        </div>
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  checkoutCart,
  clearCart,
  getCart,
  getCartErrorMessage,
  removeCartItem,
  updateCartItem
} from '../services/cart'

const router = useRouter()
const username = ref(localStorage.getItem('username') || '')
const role = ref(localStorage.getItem('role') || 'user')
const isAdmin = computed(() => role.value === 'admin')
const MAX_QUANTITY = 99

const emptyCart = () => ({ items: [], itemCount: 0, totalQuantity: 0, totalAmount: 0 })
const cart = ref(emptyCart())
const loading = ref(true)
const loadError = ref('')
const clearing = ref(false)
const checkoutLoading = ref(false)
const actionMsg = ref('')
const actionMsgType = ref('info')
const selectedBookIds = ref([])

// 正在请求后端的书籍 id，防止连续点击造成数量重复变化
const busyItems = reactive({})

const badgeText = computed(() => {
  return cart.value.totalQuantity > 99 ? '99+' : String(cart.value.totalQuantity)
})

const stockOfItem = (item) => {
  const stock = Number(item?.book?.stock)
  return Number.isFinite(stock) ? Math.max(0, Math.floor(stock)) : 0
}

const isSoldOut = (item) => stockOfItem(item) <= 0

const canCheckoutItem = (item) => {
  const stock = stockOfItem(item)
  return stock > 0 && Number(item?.quantity || 0) <= stock
}

const maxQuantityFor = (item) => Math.min(MAX_QUANTITY, stockOfItem(item))

const cartStockText = (item) => {
  const stock = stockOfItem(item)
  if (stock <= 0) {
    return '已告罄'
  }
  if (Number(item.quantity) > stock) {
    return `库存仅剩 ${stock} 本，请减少数量`
  }
  return `库存 ${stock} 本`
}

const eligibleItems = computed(() => cart.value.items.filter(canCheckoutItem))

const selectedItems = computed(() => {
  const selectedIds = new Set(selectedBookIds.value)
  return eligibleItems.value.filter(item => selectedIds.has(item.bookId))
})

const selectedItemCount = computed(() => selectedItems.value.length)

const selectedQuantity = computed(() => {
  return selectedItems.value.reduce((total, item) => total + Number(item.quantity || 0), 0)
})

const selectedAmount = computed(() => {
  return selectedItems.value.reduce((total, item) => total + Number(item.subtotal || 0), 0)
})

const allSelected = computed(() => {
  return eligibleItems.value.length > 0 && selectedItemCount.value === eligibleItems.value.length
})

const isSelectionIndeterminate = computed(() => {
  return selectedItemCount.value > 0 && !allSelected.value
})

const hasUnavailableItems = computed(() => {
  return cart.value.items.some(item => !canCheckoutItem(item))
})

const formatPrice = (price) => {
  const value = Number(price)
  return Number.isFinite(value) ? `¥${value.toFixed(2)}` : `¥${price}`
}

const showActionMsg = (text, type = 'info') => {
  actionMsg.value = text
  actionMsgType.value = type
}

const applyCart = (data, { selectAll = false } = {}) => {
  const items = Array.isArray(data?.items) ? data.items : []
  cart.value = {
    items,
    itemCount: Number(data?.itemCount) || 0,
    totalQuantity: Number(data?.totalQuantity) || 0,
    totalAmount: Number(data?.totalAmount) || 0
  }

  const validIds = new Set(items.filter(canCheckoutItem).map(item => item.bookId))
  selectedBookIds.value = selectAll
    ? Array.from(validIds)
    : selectedBookIds.value.filter(bookId => validIds.has(bookId))
}

const loadCart = async () => {
  loading.value = true
  loadError.value = ''
  try {
    applyCart(await getCart(username.value), { selectAll: true })
  } catch (error) {
    console.error('加载购物车出错:', error)
    loadError.value = getCartErrorMessage(error, '购物车加载失败，请确认后端服务已启动')
  } finally {
    loading.value = false
  }
}

const isBusy = (bookId) => !!busyItems[bookId]
const isLocked = (bookId) => clearing.value || checkoutLoading.value || isBusy(bookId)

const isSelected = (bookId) => selectedBookIds.value.includes(bookId)

const toggleItemSelection = (bookId) => {
  const item = cart.value.items.find(row => row.bookId === bookId)
  if (isLocked(bookId) || !item || !canCheckoutItem(item)) {
    return
  }
  selectedBookIds.value = isSelected(bookId)
    ? selectedBookIds.value.filter(id => id !== bookId)
    : [...selectedBookIds.value, bookId]
}

const toggleSelectAll = () => {
  if (clearing.value || checkoutLoading.value) {
    return
  }
  selectedBookIds.value = allSelected.value
    ? []
    : eligibleItems.value.map(item => item.bookId)
}

const runItemAction = async (item, action, successText) => {
  const bookId = item.bookId
  if (busyItems[bookId] || clearing.value || checkoutLoading.value) {
    return
  }
  busyItems[bookId] = true
  actionMsg.value = ''
  try {
    applyCart(await action())
    showActionMsg(successText)
  } catch (error) {
    console.error('更新购物车出错:', error)
    showActionMsg(getCartErrorMessage(error), 'error')
  } finally {
    delete busyItems[bookId]
  }
}

const changeQuantity = (item, delta) => {
  const nextQuantity = item.quantity + delta
  if (nextQuantity < 1 || nextQuantity > MAX_QUANTITY) {
    return
  }
  if (delta > 0 && nextQuantity > maxQuantityFor(item)) {
    return
  }
  runItemAction(
    item,
    () => updateCartItem(username.value, item.bookId, nextQuantity),
    `《${item.book.title}》数量已更新为 ${nextQuantity}`
  )
}

const removeItem = (item) => {
  runItemAction(
    item,
    () => removeCartItem(username.value, item.bookId),
    `已从购物车移除《${item.book.title}》`
  )
}

const clearAll = async () => {
  if (clearing.value || checkoutLoading.value || !window.confirm('确定要清空购物车里的全部书籍吗？')) {
    return
  }
  clearing.value = true
  actionMsg.value = ''
  try {
    applyCart(await clearCart(username.value))
    showActionMsg('购物车已清空')
  } catch (error) {
    console.error('清空购物车出错:', error)
    showActionMsg(getCartErrorMessage(error), 'error')
  } finally {
    clearing.value = false
  }
}

const checkoutSelected = async () => {
  if (checkoutLoading.value || clearing.value) {
    return
  }
  const bookIds = selectedItems.value.map(item => item.bookId)
  if (bookIds.length === 0) {
    showActionMsg('请先勾选要结算的书籍', 'error')
    return
  }

  const quantity = selectedQuantity.value
  const amount = selectedAmount.value
  const tip = `确认结算已选的 ${quantity} 件书籍吗？\n已选金额：${formatPrice(amount)}。\n结算后这些书籍会从购物车中移除。`
  if (!window.confirm(tip)) {
    return
  }

  checkoutLoading.value = true
  actionMsg.value = ''
  try {
    const result = await checkoutCart(username.value, bookIds)
    applyCart(result.cart)
    const summary = result.checkout || {}
    showActionMsg(
      `结算成功：共 ${Number(summary.totalQuantity) || 0} 件，合计 ${formatPrice(summary.totalAmount || 0)}，已从购物车移除`
    )
  } catch (error) {
    console.error('结算购物车出错:', error)
    showActionMsg(getCartErrorMessage(error, '结算失败，请稍后重试'), 'error')
    if (error.code === 409) {
      await loadCart()
    }
  } finally {
    checkoutLoading.value = false
  }
}

const openBookDetail = (book) => {
  router.push(`/book/${book.id}`)
}

const goHome = () => {
  router.push('/home')
}

const goMenu = (menu) => {
  router.push({ path: '/home', query: { menu } })
}

const handleLogout = () => {
  localStorage.removeItem('isLoggedIn')
  localStorage.removeItem('username')
  localStorage.removeItem('role')
  localStorage.removeItem('adminToken')
  router.push('/login')
}

onMounted(loadCart)
</script>

<style scoped>
.cart-page {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  color: #333;
  background: linear-gradient(160deg, #eef3f9 0%, #e6eef7 45%, #f6f1ea 100%);
}

.top-bar {
  z-index: 10;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding: 15px 30px;
  background-color: rgba(255, 255, 255, 0.96);
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.05);
}

.bar-left,
.user-area {
  display: flex;
  align-items: center;
  gap: 14px;
}

.top-bar h2 {
  margin: 0;
  color: #2c3e50;
  font-size: 20px;
}

.back-btn {
  padding: 7px 14px;
  color: #4a5568;
  background-color: #fff;
  border: 1px solid #d5dbe3;
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}

.back-btn:hover {
  color: #2980b9;
  border-color: #3498db;
}

.role-badge {
  display: inline-block;
  padding: 3px 10px;
  color: #fff;
  background: linear-gradient(135deg, #e67e22, #d35400);
  border-radius: 999px;
  font-size: 12px;
}

.user-info {
  color: #666;
  font-size: 14px;
}

.logout-btn {
  padding: 6px 15px;
  color: #fff;
  background-color: #e74c3c;
  border: none;
  border-radius: 4px;
  font-size: 13px;
  cursor: pointer;
}

.logout-btn:hover {
  background-color: #c0392b;
}

.main-content {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.sidebar {
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  width: 200px;
  padding: 20px 0;
  background-color: rgba(255, 255, 255, 0.95);
  border-right: 1px solid #e0e0e0;
}

.menu-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 30px;
  color: #555;
  font-size: 16px;
  cursor: pointer;
  transition: all 0.3s;
}

.menu-item:hover {
  color: #3498db;
  background-color: #f0f2f5;
}

.menu-item.active {
  color: #fff;
  background-color: #3498db;
}

.bottom-item {
  margin-top: auto;
  border-top: 1px solid #e0e0e0;
}

.cart-count {
  min-width: 22px;
  height: 22px;
  padding: 0 6px;
  box-sizing: border-box;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background-color: #e67e22;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
  line-height: 1;
}

.active .cart-count {
  color: #2980b9;
  background-color: #fff;
}

.content-area {
  flex: 1;
  min-width: 0;
  padding: 30px;
  overflow-y: auto;
}

.page-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 22px;
}

.eyebrow {
  margin: 0 0 5px;
  color: #3498db;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 1.5px;
  text-transform: uppercase;
}

.area-title {
  margin: 0 0 8px;
  color: #2c3e50;
  font-size: 24px;
}

.area-hint {
  margin: 0;
  color: #7f8c8d;
  font-size: 13px;
}

.clear-btn {
  padding: 8px 14px;
  color: #c0392b;
  background-color: rgba(255, 255, 255, 0.85);
  border: 1px solid #efb6af;
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  white-space: nowrap;
}

.clear-btn:hover:not(:disabled) {
  background-color: #fdecea;
  border-color: #e74c3c;
}

.clear-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.action-msg {
  margin: 0 0 16px;
  padding: 10px 14px;
  color: #1e8449;
  background-color: rgba(232, 248, 238, 0.96);
  border: 1px solid #bfe5cb;
  border-radius: 8px;
  font-size: 13px;
}

.action-msg.error {
  color: #c0392b;
  background-color: #fdecea;
  border-color: #f3c1bb;
}

.state-card,
.empty-cart {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 34px;
  color: #7f8c8d;
  background-color: rgba(255, 255, 255, 0.94);
  border-radius: 14px;
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.06);
  font-size: 14px;
}

.error-card {
  flex-direction: column;
  gap: 14px;
  color: #c0392b;
}

.error-card p {
  margin: 0;
}

.loading-dot {
  width: 9px;
  height: 9px;
  margin-right: 9px;
  background-color: #3498db;
  border-radius: 50%;
  animation: pulse 1s ease-in-out infinite;
}

@keyframes pulse {
  50% {
    opacity: 0.3;
    transform: scale(0.75);
  }
}

.empty-cart {
  flex-direction: column;
  min-height: 280px;
  box-sizing: border-box;
  text-align: center;
}

.empty-icon {
  margin-bottom: 10px;
  font-size: 52px;
  filter: grayscale(0.2);
}

.empty-cart h4 {
  margin: 0 0 8px;
  color: #2c3e50;
  font-size: 20px;
}

.empty-cart p {
  max-width: 420px;
  margin: 0 0 20px;
  line-height: 1.7;
}

.primary-btn {
  padding: 10px 22px;
  color: #fff;
  background-color: #3498db;
  border: none;
  border-radius: 7px;
  font-size: 14px;
  cursor: pointer;
  transition: background-color 0.2s;
}

.primary-btn:hover {
  background-color: #2980b9;
}

.cart-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 260px;
  align-items: start;
  gap: 22px;
}

.cart-list {
  display: flex;
  flex-direction: column;
  gap: 13px;
  min-width: 0;
}

.list-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 11px 16px;
  color: #4a5568;
  background-color: rgba(255, 255, 255, 0.92);
  border: 1px solid rgba(227, 232, 239, 0.9);
  border-radius: 10px;
  font-size: 13px;
}

.select-all-label {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: #2c3e50;
  font-weight: 600;
  cursor: pointer;
}

.select-checkbox,
.item-checkbox {
  width: 18px;
  height: 18px;
  margin: 0;
  flex-shrink: 0;
  accent-color: #e67e22;
  cursor: pointer;
}

.select-checkbox:disabled,
.item-checkbox:disabled {
  cursor: not-allowed;
}

.selection-hint {
  color: #7f8c8d;
  font-size: 12px;
}

.unavailable-hint {
  color: #c0392b;
}

.cart-item {
  display: flex;
  gap: 18px;
  padding: 18px;
  background-color: rgba(255, 255, 255, 0.97);
  border: 1px solid rgba(227, 232, 239, 0.9);
  border-radius: 13px;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.05);
  transition: opacity 0.2s, box-shadow 0.2s;
}

.item-checkbox {
  margin-top: 5px;
}

.cart-item:hover {
  box-shadow: 0 7px 20px rgba(0, 0, 0, 0.08);
}

.cart-item.busy {
  opacity: 0.65;
}

.cart-cover {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 96px;
  width: 96px;
  height: 132px;
  padding: 10px;
  box-sizing: border-box;
  color: #fff;
  border: none;
  border-radius: 8px;
  box-shadow: 0 5px 12px rgba(0, 0, 0, 0.16);
  font-size: 16px;
  font-weight: 700;
  line-height: 1.35;
  text-align: center;
  text-shadow: 1px 1px 3px rgba(0, 0, 0, 0.3);
  cursor: pointer;
}

.cart-info {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.item-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.item-title {
  padding: 0;
  color: #2c3e50;
  background: none;
  border: none;
  font-family: inherit;
  font-size: 17px;
  font-weight: 700;
  text-align: left;
  cursor: pointer;
}

.item-title:hover {
  color: #2980b9;
}

.item-author {
  margin: 4px 0 0;
  color: #7f8c8d;
  font-size: 13px;
}

.remove-btn {
  padding: 4px 8px;
  color: #a94442;
  background: none;
  border: 1px solid transparent;
  border-radius: 5px;
  font-size: 12px;
  cursor: pointer;
  white-space: nowrap;
}

.remove-btn:hover:not(:disabled) {
  background-color: #fdecea;
  border-color: #f3c1bb;
}

.remove-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.item-intro {
  margin: 10px 0 14px;
  color: #5e6a78;
  font-size: 13px;
  line-height: 1.65;
}

.item-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: auto;
  padding-top: 11px;
  border-top: 1px dashed #e3e6ea;
}

.price-box {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.unit-price {
  color: #8a94a0;
  font-size: 12px;
}

.stock-note {
  color: #1e8449;
  font-size: 12px;
  font-weight: 600;
}

.stock-note.warning {
  color: #b9770e;
}

.stock-note.empty {
  color: #c0392b;
}

.subtotal {
  color: #e74c3c;
  font-size: 15px;
}

.quantity-control {
  display: flex;
  align-items: center;
  gap: 7px;
}

.quantity-label {
  margin-right: 3px;
  color: #8a94a0;
  font-size: 12px;
}

.step-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 29px;
  height: 29px;
  padding: 0;
  color: #3498db;
  background-color: #f7fafd;
  border: 1px solid #d7e1ec;
  border-radius: 6px;
  font-size: 17px;
  line-height: 1;
  cursor: pointer;
}

.step-btn:hover:not(:disabled) {
  color: #fff;
  background-color: #3498db;
  border-color: #3498db;
}

.step-btn:disabled {
  color: #b8c2cc;
  background-color: #f5f6f8;
  cursor: not-allowed;
}

.quantity-value {
  min-width: 30px;
  color: #2c3e50;
  font-size: 14px;
  font-weight: 700;
  text-align: center;
  font-variant-numeric: tabular-nums;
}

.cart-summary {
  position: sticky;
  top: 0;
  padding: 22px;
  background-color: rgba(255, 255, 255, 0.97);
  border-radius: 13px;
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.07);
}

.summary-title {
  margin: 0 0 18px;
  padding-left: 10px;
  color: #2c3e50;
  border-left: 4px solid #3498db;
  font-size: 17px;
  font-weight: 700;
}

.summary-row {
  display: flex;
  justify-content: space-between;
  margin-bottom: 11px;
  color: #7f8c8d;
  font-size: 13px;
}

.summary-row b {
  color: #4a5568;
  font-weight: 600;
}

.all-row {
  margin-top: 13px;
  padding-top: 11px;
  border-top: 1px dashed #e3e6ea;
}

.summary-total {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin: 16px 0 18px;
  padding-top: 15px;
  color: #2c3e50;
  border-top: 1px dashed #dfe4ea;
  font-size: 14px;
  font-weight: 600;
}

.summary-total strong {
  color: #e74c3c;
  font-size: 24px;
  font-variant-numeric: tabular-nums;
}

.checkout-btn {
  width: 100%;
  box-sizing: border-box;
  padding: 12px 14px;
  color: #fff;
  background: linear-gradient(135deg, #f39c12, #e67e22);
  border: none;
  border-radius: 7px;
  box-shadow: 0 5px 13px rgba(230, 126, 34, 0.25);
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
  transition: transform 0.15s, box-shadow 0.15s, opacity 0.15s;
}

.checkout-btn:hover:not(:disabled) {
  box-shadow: 0 7px 17px rgba(230, 126, 34, 0.34);
  transform: translateY(-1px);
}

.checkout-btn:disabled {
  color: #8a94a0;
  background: #e8ecf1;
  box-shadow: none;
  cursor: not-allowed;
}

.continue-btn {
  width: 100%;
  box-sizing: border-box;
  margin-top: 10px;
  padding: 10px 14px;
  color: #4a5568;
  background-color: #f7f9fc;
  border: 1px solid #d7e1ec;
  border-radius: 7px;
  font-size: 14px;
  cursor: pointer;
  transition: all 0.2s;
}

.continue-btn:hover {
  color: #2980b9;
  background-color: #eef6fc;
  border-color: #3498db;
}

.summary-tip {
  margin: 13px 0 0;
  color: #98a2ae;
  font-size: 12px;
  line-height: 1.6;
  text-align: center;
}

@media (max-width: 900px) {
  .cart-layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .cart-summary {
    position: static;
  }
}

@media (max-width: 680px) {
  .top-bar {
    padding: 12px 16px;
  }

  .bar-left h2,
  .user-info {
    display: none;
  }

  .sidebar {
    width: 118px;
  }

  .menu-item {
    padding: 16px 16px;
    font-size: 14px;
  }

  .content-area {
    padding: 20px 14px;
  }

  .page-heading {
    align-items: flex-start;
  }

  .cart-item {
    gap: 12px;
    padding: 14px;
  }

  .cart-cover {
    flex-basis: 72px;
    width: 72px;
    height: 102px;
    font-size: 13px;
  }

  .item-foot {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
