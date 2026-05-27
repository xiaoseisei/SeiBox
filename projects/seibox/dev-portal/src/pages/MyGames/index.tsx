import { useEffect, useState } from 'react';
import { history } from 'umi';
import {
  AppstoreOutlined,
  ArrowLeftOutlined,
  CloudUploadOutlined,
  DeleteOutlined,
  FileProtectOutlined,
  PlusOutlined,
  UndoOutlined,
} from '@ant-design/icons';
import {
  Button,
  Card,
  Empty,
  List,
  Modal,
  Segmented,
  Space,
  Tag,
  Typography,
  message,
} from 'antd';
import {
  archiveGame,
  listGamesByStatus,
  restoreGame,
  submitGameForReview,
  type GameSummary,
} from '../../services/api';

const { Title, Text, Paragraph } = Typography;

const statusColors: Record<string, string> = {
  draft: 'default',
  published: 'success',
  archived: 'warning',
};

const statusLabels: Record<string, string> = {
  draft: '草稿',
  published: '已发布',
  archived: '已归档',
};

const reviewStatusColors: Record<string, string> = {
  pending_review: 'orange',
  approved: 'green',
  rejected: 'red',
};

const reviewStatusLabels: Record<string, string> = {
  pending_review: '待审',
  approved: '已通过',
  rejected: '已驳回',
};

export default function MyGamesPage() {
  const [statusView, setStatusView] = useState<'active' | 'archived'>('active');
  const [games, setGames] = useState<GameSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [archivingId, setArchivingId] = useState<number | null>(null);
  const [restoringId, setRestoringId] = useState<number | null>(null);
  const [submittingId, setSubmittingId] = useState<number | null>(null);

  useEffect(() => {
    void loadGames();
  }, [statusView]);

  const loadGames = async () => {
    setLoading(true);
    try {
      const list = await listGamesByStatus(statusView);
      setGames(list);
    } catch {
      setGames([]);
    } finally {
      setLoading(false);
    }
  };

  const handleArchive = (game: GameSummary) => {
    Modal.confirm({
      title: `确认归档「${game.name}」？`,
      content:
        '归档后游戏不会被物理删除，但会被标记为已归档。后续可以继续通过“恢复”回到草稿状态。',
      okText: '确认归档',
      okType: 'danger',
      cancelText: '取消',
      onOk: async () => {
        setArchivingId(game.id);
        try {
          await archiveGame(game.id);
          message.success(`已归档游戏「${game.name}」`);
          await loadGames();
        } catch (error) {
          message.error(error instanceof Error ? error.message : '归档失败');
        } finally {
          setArchivingId(null);
        }
      },
    });
  };

  const handleRestore = (game: GameSummary) => {
    Modal.confirm({
      title: `确认恢复「${game.name}」？`,
      content: '恢复后游戏将回到草稿状态，方便继续编辑和重新发布。',
      okText: '确认恢复',
      cancelText: '取消',
      onOk: async () => {
        setRestoringId(game.id);
        try {
          await restoreGame(game.id);
          message.success(`已恢复游戏「${game.name}」`);
          await loadGames();
        } catch (error) {
          message.error(error instanceof Error ? error.message : '恢复失败');
        } finally {
          setRestoringId(null);
        }
      },
    });
  };

  const handleSubmitForReview = (game: GameSummary) => {
    Modal.confirm({
      title: `提交审核「${game.name}」？`,
      content: '提交后游戏会进入待审状态，请确认内容和版本已经准备完毕。',
      okText: '提交审核',
      cancelText: '取消',
      onOk: async () => {
        setSubmittingId(game.id);
        try {
          await submitGameForReview(game.id);
          message.success(`已提交游戏「${game.name}」审核`);
          await loadGames();
        } catch (error) {
          message.error(error instanceof Error ? error.message : '提交失败');
        } finally {
          setSubmittingId(null);
        }
      },
    });
  };

  return (
    <div>
      <div style={{ marginBottom: 24 }}>
        <Title level={3} style={{ margin: 0 }}>
          我的游戏
        </Title>
        <Text type="secondary">
          管理当前开发者名下的游戏对象，并从这里进入发布与版本管理流程。
        </Text>
        <div style={{ marginTop: 8 }}>
          <Space wrap>
            <Button
              size="small"
              icon={<ArrowLeftOutlined />}
              onClick={() => history.push('/dashboard')}
            >
              工作台
            </Button>
            <Button
              type="primary"
              size="small"
              icon={<PlusOutlined />}
              onClick={() => history.push('/dashboard')}
            >
              新增游戏
            </Button>
            <Button
              size="small"
              icon={<FileProtectOutlined />}
              onClick={() => history.push('/review-queue')}
            >
              审核队列
            </Button>
          </Space>
        </div>
      </div>

      <Card style={{ borderRadius: 16 }} loading={loading}>
        <div style={{ marginBottom: 16 }}>
          <Segmented
            value={statusView}
            onChange={(value) => setStatusView(value as 'active' | 'archived')}
            options={[
              { label: '活跃游戏', value: 'active' },
              { label: '已归档', value: 'archived' },
            ]}
          />
        </div>

        {games.length === 0 ? (
          <Empty
            image={Empty.PRESENTED_IMAGE_SIMPLE}
            description={
              statusView === 'active'
                ? '当前开发者名下还没有活跃游戏'
                : '当前没有已归档游戏'
            }
          >
            {statusView === 'active' ? (
              <Button
                type="primary"
                icon={<PlusOutlined />}
                onClick={() => history.push('/dashboard')}
              >
                前往创建
              </Button>
            ) : null}
          </Empty>
        ) : (
          <List
            dataSource={games}
            renderItem={(game) => (
              <List.Item
                actions={[
                  <Button
                    key="release"
                    type="link"
                    icon={<CloudUploadOutlined />}
                    onClick={() => history.push(`/release-studio?gameId=${game.id}`)}
                    disabled={statusView === 'archived'}
                  >
                    进入发布台
                  </Button>,
                  <Button
                    key="versions"
                    type="link"
                    icon={<AppstoreOutlined />}
                    onClick={() => history.push(`/games/${game.id}/versions`)}
                  >
                    版本列表
                  </Button>,
                  statusView === 'active' ? (
                    <Button
                      key="submit"
                      type="link"
                      loading={submittingId === game.id}
                      onClick={() => handleSubmitForReview(game)}
                      disabled={game.reviewStatus === 'pending_review'}
                    >
                      提交审核
                    </Button>
                  ) : null,
                  statusView === 'active' ? (
                    <Button
                      key="archive"
                      type="link"
                      danger
                      icon={<DeleteOutlined />}
                      loading={archivingId === game.id}
                      onClick={() => handleArchive(game)}
                      disabled={game.status === 'archived'}
                    >
                      归档
                    </Button>
                  ) : (
                    <Button
                      key="restore"
                      type="link"
                      icon={<UndoOutlined />}
                      loading={restoringId === game.id}
                      onClick={() => handleRestore(game)}
                    >
                      恢复
                    </Button>
                  ),
                ]}
              >
                <List.Item.Meta
                  title={
                    <Space wrap>
                      <span>{game.name}</span>
                      <Tag color={statusColors[game.status] || 'default'}>
                        {statusLabels[game.status] || game.status}
                      </Tag>
                      <Tag color={reviewStatusColors[game.reviewStatus || ''] || 'default'}>
                        {reviewStatusLabels[game.reviewStatus || ''] || game.reviewStatus || '未知'}
                      </Tag>
                    </Space>
                  }
                  description={
                    <div>
                      <Paragraph style={{ marginBottom: 8 }}>
                        {game.description || '暂无游戏描述'}
                      </Paragraph>
                      <Space size="middle" wrap>
                        <Text type="secondary">分类：{game.category}</Text>
                        <Text type="secondary">最新版本：{game.latestVersion ?? '-'}</Text>
                        <Text type="secondary">安装量：{game.installCount}</Text>
                        <Text type="secondary">
                          审核状态：
                          {reviewStatusLabels[game.reviewStatus || ''] || game.reviewStatus || '未知'}
                        </Text>
                        {game.reviewedBy ? (
                          <Text type="secondary">审核人：{game.reviewedBy}</Text>
                        ) : null}
                        {game.reviewComment ? (
                          <Text type="secondary">审核意见：{game.reviewComment}</Text>
                        ) : null}
                      </Space>
                    </div>
                  }
                />
              </List.Item>
            )}
          />
        )}
      </Card>
    </div>
  );
}
