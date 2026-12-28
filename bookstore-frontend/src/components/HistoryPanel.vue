<template>
  <section class="history-panel" aria-label="历史记录">
    <p class="history-lead">
      当前账号 <strong>{{ username }}</strong> 的历史记录。浏览与购买两类记录分开保存、分别统计。
    </p>

    <div v-if="loading" class="history-state">
      <span class="state-dot"></span>
      正在加载历史记录...
    </div>

    <div v-else-if="error" class="history-state error-state">
      <p>{{ error }}</p>
      <button type="button" class="retry-btn" @click="loadHistory">重新加载</button>
    </div>

    <template v-else>
      <!-- 两类记录各自一张统计卡片，点击切换下方明细 -->
      <div class="type-switch" role="tablist" aria-label="历史记录类型">
        <button
          type="button"
          role="tab"
          class="type-card browse-card"
          :class="{ active: activeType === 'browse' }"
          :aria-selected="activeType === 'browse'"
          @click="activeType = 'browse'"
        >
          <span class="type-icon" aria-hidden="true">📖</span>
          <span class="type-copy">
            <span class="type-name">浏览记录</span>
            <span class="type-desc">进入书籍详情页时自动记录点击时间</span>
          </span>
          <span class="type-stats">
            <strong>{{ browse.totalCount }}<small> 次</small></strong>
            <span>浏览过 {{ browse.bookCount }} 本书</span>
          </span>
        </button>

        <button
          type="button"
          role="tab"
          class="type-card purchase-card"
          :class="{ active: activeType === 'purchase' }"
          :aria-selected="activeType === 'purchase'"
          @click="activeType = 'purchase'"
        >
          <span class="type-icon" aria-hidden="true">🧾</span>
          <span class="type-copy">
            <span class="type-name">购买记录</span>
            <span class="type-desc">购物车结算成功后自动记录</span>
          </span>
          <span class="type-stats">
            <strong>{{ formatPrice(purchase.totalAmount) }}</strong>
            <span>{{ purchase.orderCount }} 笔购买 · 共 {{ purchase.totalQuantity }} 件</span>
          </span>
        </button>
      </div>

      <!-- 浏览明细 -->
      <div
        v-if="activeType === 'browse'"
        class="records-card browse-records"
        role="tabpanel"
        aria-label="浏览记录明细"
      >
        <div class="records-head">
          <div>
            <h4>浏览明细</h4>
            <p>每次进入一本书的详情页记一次，按点击时间从新到旧排列</p>
          </div>
          <span class="records-count">共 {{ browse.totalCount }} 条</span>
        </div>

        <div v-if="browse.records.length === 0" class="records-empty">
          <span class="empty-icon" aria-hidden="true">📖</span>
          <p class="empty-title">还没有浏览记录</p>
          <p>在书架上点击任意一本书进入详情页，这里就会留下点击时间。</p>
        </div>

        <ol v-else class="browse-list">
          <li v-for="record in browse.records" :key="record.id" class="browse-row">
            <div
              class="mini-cover"
              :style="{ background: record.coverColor || '#5e81ac' }"
              aria-hidden="true"
            >
              {{ firstChar(record.bookTitle) }}
            </div>

            <div class="record-main">
              <button
                v-if="record.bookId"
                type="button"
                class="record-title clickable"
                :title="`再次查看《${record.bookTitle}》`"
                @click="openBook(record.bookId)"
              >
                {{ record.bookTitle }}
              </button>
              <span v-else class="record-title">{{ record.bookTitle }}</span>
              <p class="record-sub">
                {{ record.bookAuthor || '未知作者' }}
                <span v-if="!record.bookId" class="removed-tag">书籍已下架</span>
                <span v-else class="detail-link">查看详情 →</span>
              </p>
            </div>

            <div class="record-time">
              <span class="time-label">点击时间</span>
              <time :datetime="record.clickTime">{{ formatDateTime(record.clickTime) }}</time>
            </div>
          </li>
        </ol>
      </div>

      <!-- 购买明细 -->
      <div
        v-else
        class="records-card purchase-records"
        role="tabpanel"
        aria-label="购买记录明细"
      >
        <div class="records-head">
          <div>
            <h4>购买明细</h4>
            <p>一次成功结算记为一笔，金额与数量以结算时后端返回的结果为准</p>
          </div>
          <div class="purchase-totals">
            <span>累计购买 <b>{{ purchase.totalQuantity }}</b> 件</span>
            <span>累计消费 <b>{{ formatPrice(purchase.totalAmount) }}</b></span>
          </div>
        </div>

        <div v-if="purchase.records.length === 0" class="records-empty">
          <span class="empty-icon" aria-hidden="true">🧾</span>
          <p class="empty-title">还没有购买记录</p>
          <p>把喜欢的书加入购物车并完成结算，这里就会记录购买时间、金额和数量。</p>
        </div>

        <div v-else class="purchase-list">
          <article v-for="order in purchase.records" :key="order.id" class="purchase-row">
            <header class="purchase-head">
              <div class="purchase-when">
                <span class="order-no">购买单 #{{ order.id }}</span>
                <span class="purchase-time">
                  <span class="time-label">购买时间</span>
                  <time :datetime="order.purchaseTime">{{ formatDateTime(order.purchaseTime) }}</time>
                </span>
              </div>
              <div class="purchase-amount">
                <span class="amount-label">实付金额</span>
                <strong>{{ formatPrice(order.totalAmount) }}</strong>
              </div>
            </header>

            <div class="purchase-summary">
              <span>{{ order.itemCount }} 种书籍</span>
              <span>共 {{ order.totalQuantity }} 件</span>
            </div>

            <ul v-if="order.items && order.items.length > 0" class="line-list">
              <li v-for="item in order.items" :key="item.id" class="line-item">
                <div class="line-book">
                  <button
                    v-if="item.bookId"
                    type="button"
                    class="line-title clickable"
                    :title="`查看《${item.bookTitle}》`"
                    @click="openBook(item.bookId)"
                  >
                    {{ item.bookTitle }}
                  </button>
                  <span v-else class="line-title">{{ item.bookTitle }}</span>
                  <span v-if="!item.bookId" class="removed-tag">书籍已下架</span>
                </div>
                <div class="line-numbers">
                  <span>单价 {{ formatPrice(item.unitPrice) }}</span>
                  <span class="multiply">×</span>
                  <span>{{ item.quantity }} 件</span>
                  <span class="equals">小计</span>
                  <b>{{ formatPrice(item.subtotal) }}</b>
                </div>
              </li>
            </ul>
          </article>
        </div>
      </div>
    </template>
  </section>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getHistory, getHistoryErrorMessage } from '../services/history'

const props = defineProps({
  username: {
    type: String,
    required: true
  }
})

const router = useRouter()
const loading = ref(true)
const error = ref('')
const history = ref(null)
const activeType = ref('browse')

const browse = computed(() => ({
  totalCount: 0,
  bookCount: 0,
  records: [],
  ...(history.value?.browse || {})
}))

const purchase = computed(() => ({
  orderCount: 0,
  totalQuantity: 0,
  totalAmount: 0,
  records: [],
  ...(history.value?.purchase || {})
}))

const loadHistory = async () => {
  loading.value = true
  error.value = ''
  try {
    history.value = await getHistory(props.username)
  } catch (err) {
    console.error('加载历史记录出错:', err)
    error.value = getHistoryErrorMessage(err, '历史记录加载失败，请确认后端服务已启动')
  } finally {
    loading.value = false
  }
}

const formatPrice = (value) => {
  const amount = Number(value)
  return Number.isFinite(amount) ? `¥${amount.toFixed(2)}` : `¥${value}`
}

// 后端 LocalDateTime 形如 2026-09-14T10:20:30，直接按服务器时间展示，避免浏览器时区换算
const formatDateTime = (value) => {
  if (!value) {
    return '--'
  }
  const text = String(value).replace('T', ' ')
  return text.length >= 19 ? text.slice(0, 19) : text
}

const firstChar = (title) => {
  return (title || '书').trim().charAt(0) || '书'
}

const openBook = (bookId) => {
  if (!bookId) {
    return
  }
  router.push(`/book/${bookId}`)
}

onMounted(loadHistory)
</script>

<style scoped>
.history-panel {
  max-width: 960px;
  color: #4a5568;
  text-align: left;
}

.history-lead {
  margin: -8px 0 18px;
  color: #7f8c8d;
  font-size: 13px;
  line-height: 1.7;
}

.history-lead strong {
  color: #2c3e50;
}

.history-state {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 22px 24px;
  color: #7f8c8d;
  background: rgba(255, 255, 255, 0.95);
  border: 1px solid #e6eaf0;
  border-radius: 12px;
  font-size: 14px;
}

.state-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #3498db;
  box-shadow: 0 0 0 4px rgba(52, 152, 219, 0.15);
}

.error-state {
  flex-direction: column;
  align-items: flex-start;
  color: #c0392b;
  background: #fff7f6;
  border-color: #f3c1bb;
}

.error-state p {
  margin: 0;
  line-height: 1.6;
}

.retry-btn {
  padding: 6px 14px;
  color: #fff;
  background: #3498db;
  border: none;
  border-radius: 6px;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}

.retry-btn:hover {
  background: #2980b9;
}

/* 两类统计入口 */
.type-switch {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}

.type-card {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  padding: 17px 18px;
  color: inherit;
  background: rgba(255, 255, 255, 0.96);
  border: 2px solid transparent;
  border-radius: 14px;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.06);
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: transform 0.2s, border-color 0.2s, box-shadow 0.2s;
}

.type-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.09);
}

.type-card:focus-visible {
  outline: 3px solid rgba(52, 152, 219, 0.35);
  outline-offset: 2px;
}

.browse-card.active {
  border-color: #3498db;
  box-shadow: 0 8px 22px rgba(52, 152, 219, 0.18);
}

.purchase-card.active {
  border-color: #e67e22;
  box-shadow: 0 8px 22px rgba(230, 126, 34, 0.18);
}

.type-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 42px;
  height: 42px;
  border-radius: 11px;
  font-size: 21px;
}

.browse-card .type-icon {
  background: #eaf4fc;
}

.purchase-card .type-icon {
  background: #fff2e5;
}

.type-copy {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.type-name {
  color: #2c3e50;
  font-size: 15px;
  font-weight: 700;
}

.type-desc {
  color: #95a0ad;
  font-size: 11px;
  line-height: 1.5;
}

.type-stats {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  flex-shrink: 0;
  gap: 3px;
  white-space: nowrap;
}

.type-stats strong {
  font-size: 21px;
  line-height: 1.15;
}

.type-stats strong small {
  font-size: 12px;
  font-weight: 500;
}

.type-stats > span {
  color: #7f8c8d;
  font-size: 11px;
}

.browse-card .type-stats strong {
  color: #2980b9;
}

.purchase-card .type-stats strong {
  color: #d35400;
}

/* 明细容器 */
.records-card {
  padding: 22px 24px;
  background: rgba(255, 255, 255, 0.96);
  border-radius: 14px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.06);
}

.records-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 14px;
  padding-bottom: 14px;
  border-bottom: 1px solid #edf0f4;
}

.records-head h4 {
  margin: 0 0 4px;
  color: #2c3e50;
  font-size: 16px;
}

.records-head p {
  margin: 0;
  color: #95a0ad;
  font-size: 12px;
  line-height: 1.6;
}

.records-count {
  flex-shrink: 0;
  padding: 4px 10px;
  color: #2980b9;
  background: #eaf4fc;
  border-radius: 999px;
  font-size: 12px;
}

.purchase-totals {
  display: flex;
  flex-shrink: 0;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
  color: #7f8c8d;
  font-size: 12px;
  white-space: nowrap;
}

.purchase-totals b {
  color: #d35400;
  font-weight: 700;
}

.records-empty {
  padding: 36px 12px 30px;
  color: #95a0ad;
  font-size: 13px;
  line-height: 1.7;
  text-align: center;
}

.records-empty .empty-icon {
  display: block;
  margin-bottom: 8px;
  font-size: 32px;
}

.records-empty .empty-title {
  margin: 0 0 4px;
  color: #34495e;
  font-size: 15px;
  font-weight: 700;
}

/* 浏览明细 */
.browse-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.browse-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 13px 2px;
  border-bottom: 1px solid #f0f2f5;
}

.browse-row:last-child {
  padding-bottom: 2px;
  border-bottom: none;
}

.mini-cover {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 40px;
  height: 54px;
  color: #fff;
  border-radius: 5px;
  box-shadow: inset -5px 0 0 rgba(0, 0, 0, 0.12), 0 3px 7px rgba(0, 0, 0, 0.12);
  font-size: 16px;
  font-weight: 700;
  text-shadow: 0 1px 2px rgba(0, 0, 0, 0.25);
}

.record-main {
  flex: 1;
  min-width: 0;
}

.record-title {
  display: inline;
  max-width: 100%;
  margin: 0;
  padding: 0;
  overflow: hidden;
  color: #2c3e50;
  background: none;
  border: none;
  font: inherit;
  font-size: 15px;
  font-weight: 700;
  line-height: 1.5;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.record-title.clickable,
.line-title.clickable {
  cursor: pointer;
  transition: color 0.2s;
}

.record-title.clickable:hover,
.line-title.clickable:hover {
  color: #2980b9;
  text-decoration: underline;
}

.record-sub {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin: 3px 0 0;
  color: #95a0ad;
  font-size: 12px;
}

.detail-link {
  display: none;
  color: #3498db;
}

.browse-row:hover .detail-link {
  display: inline;
}

.removed-tag {
  padding: 1px 7px;
  color: #8d97a4;
  background: #eef1f4;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 400;
  white-space: nowrap;
}

.record-time {
  display: flex;
  flex-shrink: 0;
  flex-direction: column;
  align-items: flex-end;
  gap: 3px;
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.time-label {
  color: #9aa5b1;
  font-size: 11px;
  letter-spacing: 0.5px;
}

.record-time time {
  color: #34495e;
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12.5px;
}

/* 购买明细 */
.purchase-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.purchase-row {
  overflow: hidden;
  background: #fbfcfd;
  border: 1px solid #e9edf2;
  border-left: 4px solid #e67e22;
  border-radius: 11px;
}

.purchase-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 16px 10px;
}

.purchase-when {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 14px;
  min-width: 0;
}

.order-no {
  padding: 3px 9px;
  color: #b9530b;
  background: #fff1e3;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}

.purchase-time {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  color: #34495e;
  font-size: 12.5px;
  font-variant-numeric: tabular-nums;
}

.purchase-time time {
  font-family: Consolas, Monaco, 'Courier New', monospace;
}

.purchase-amount {
  display: flex;
  align-items: baseline;
  flex-shrink: 0;
  gap: 8px;
  white-space: nowrap;
}

.amount-label {
  color: #9aa5b1;
  font-size: 11px;
}

.purchase-amount strong {
  color: #d35400;
  font-size: 21px;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
}

.purchase-summary {
  display: flex;
  gap: 8px;
  padding: 0 16px 12px;
}

.purchase-summary span {
  padding: 2px 8px;
  color: #7f8c8d;
  background: #eef2f5;
  border-radius: 4px;
  font-size: 11px;
}

.line-list {
  margin: 0;
  padding: 2px 16px;
  list-style: none;
  background: #fff;
  border-top: 1px dashed #e3e8ee;
}

.line-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px 18px;
  flex-wrap: wrap;
  padding: 10px 0;
  border-bottom: 1px solid #f1f3f6;
}

.line-item:last-child {
  border-bottom: none;
}

.line-book {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.line-title {
  margin: 0;
  padding: 0;
  overflow: hidden;
  color: #2c3e50;
  background: none;
  border: none;
  font: inherit;
  font-size: 13.5px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.line-numbers {
  display: flex;
  align-items: center;
  gap: 7px;
  color: #7f8c8d;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.line-numbers .multiply {
  color: #b0bac5;
}

.line-numbers .equals {
  margin-left: 3px;
  color: #95a0ad;
}

.line-numbers b {
  color: #2c3e50;
  font-size: 13px;
}

@media (max-width: 900px) {
  .type-switch {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 680px) {
  .records-card {
    padding: 17px 15px;
  }

  .records-head {
    flex-direction: column;
    gap: 8px;
  }

  .purchase-totals {
    align-items: flex-start;
  }

  .type-card {
    flex-wrap: wrap;
    padding: 14px;
  }

  .type-stats {
    align-items: flex-start;
    width: 100%;
    flex-direction: row;
    align-items: baseline;
    gap: 8px;
    padding-left: 54px;
  }

  .browse-row {
    flex-wrap: wrap;
    gap: 10px 12px;
  }

  .record-main {
    flex-basis: calc(100% - 56px);
  }

  .record-time {
    align-items: flex-start;
    width: 100%;
    padding-left: 52px;
  }

  .record-time .time-label::after {
    content: '：';
  }

  .record-time {
    flex-direction: row;
    align-items: baseline;
    gap: 4px;
  }

  .purchase-head {
    flex-wrap: wrap;
    align-items: flex-start;
  }

  .purchase-amount {
    flex-direction: column;
    align-items: flex-start;
    gap: 1px;
  }

  .line-numbers {
    flex-wrap: wrap;
    white-space: normal;
  }
}
</style>
