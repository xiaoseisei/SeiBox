import { useState, useCallback, useEffect, useMemo } from 'react';
import { history, useLocation } from 'umi';
import { Card, Spin, Alert, Button, Space, Typography, Row, Col } from 'antd';
import { ArrowLeftOutlined, ReloadOutlined } from '@ant-design/icons';
import StepNavigator from '../../components/release/StepNavigator';
import PackageDropzone from '../../components/release/PackageDropzone';
import PackageSummary from '../../components/release/PackageSummary';
import ValidationChecklist from '../../components/release/ValidationChecklist';
import PublishForm from '../../components/release/PublishForm';
import PublishSuccess from '../../components/release/PublishSuccess';
import PublishSidebar from '../../components/release/PublishSidebar';
import {
  inspectPackage,
  listGames,
  publishVersion,
  type InspectResult,
  type PublishResult,
  type GameSummary,
} from '../../services/api';
import type { StudioStep } from '../../components/release/StepNavigator';
import type { PublishFormValues } from '../../components/release/PublishForm';

type PageState =
  | { phase: 'upload' }
  | { phase: 'uploading' }
  | { phase: 'inspect'; result: InspectResult }
  | { phase: 'publishing'; result: InspectResult }
  | { phase: 'publish'; result: PublishResult; inspectResult: InspectResult }
  | { phase: 'error'; message: string };

const { Title, Text } = Typography;

export default function ReleaseStudioPage() {
  const location = useLocation();
  const presetGameId = useMemo(() => {
    const searchParams = new URLSearchParams(location.search);
    const raw = searchParams.get('gameId');
    const parsed = raw ? Number(raw) : undefined;
    return parsed && parsed > 0 ? parsed : undefined;
  }, [location.search]);

  const [pageState, setPageState] = useState<PageState>({ phase: 'upload' });
  const [publishValues, setPublishValues] = useState<PublishFormValues>({
    gameId: presetGameId,
    changelog: '',
    forceUpdate: false,
  });
  const [games, setGames] = useState<GameSummary[]>([]);
  const [gamesLoading, setGamesLoading] = useState(true);

  useEffect(() => {
    setGamesLoading(true);
    listGames()
      .then((gameList) => {
        setGames(gameList);
        setPublishValues((current) => ({
          ...current,
          gameId: current.gameId ?? presetGameId ?? gameList[0]?.id,
        }));
      })
      .catch(() => {
        setGames([]);
      })
      .finally(() => setGamesLoading(false));
  }, [presetGameId]);

  const currentStep: StudioStep =
    pageState.phase === 'upload' || pageState.phase === 'uploading'
      ? 'upload'
      : pageState.phase === 'inspect' || pageState.phase === 'publishing'
        ? 'inspect'
        : 'publish';

  const handleFileSelected = useCallback(async (file: File) => {
    setPageState({ phase: 'uploading' });

    try {
      const result = await inspectPackage(file);
      setPageState({ phase: 'inspect', result });
    } catch (err) {
      setPageState({
        phase: 'error',
        message: err instanceof Error ? err.message : '预检识别失败',
      });
    }
  }, []);

  const handlePublishFormChange = useCallback((values: PublishFormValues) => {
    setPublishValues(values);
  }, []);

  const handlePublish = useCallback(async () => {
    const state = pageState;
    if (state.phase !== 'inspect') return;
    if (!publishValues.gameId) {
      setPageState({
        phase: 'error',
        message: '请选择目标游戏后再发布',
      });
      return;
    }

    setPageState({ phase: 'publishing', result: state.result });

    try {
      const token = state.result.inspectToken;
      const version = state.result.manifest.version;

      const publishResult = await publishVersion(
        publishValues.gameId,
        token,
        version,
        publishValues.changelog,
        publishValues.forceUpdate,
      );

      setPageState({
        phase: 'publish',
        result: publishResult,
        inspectResult: state.result,
      });
    } catch (err) {
      setPageState({
        phase: 'error',
        message: err instanceof Error ? err.message : '发布失败',
      });
    }
  }, [pageState, publishValues]);

  const handleReset = useCallback(() => {
    setPageState({ phase: 'upload' });
    setPublishValues((current) => ({
      gameId: current.gameId ?? games[0]?.id,
      changelog: '',
      forceUpdate: false,
    }));
  }, [games]);

  const selectedGame =
    games.find((game) => game.id === publishValues.gameId) ?? null;

  const handleViewVersions = useCallback(() => {
    if (publishValues.gameId) {
      history.push(`/games/${publishValues.gameId}/versions`);
    }
  }, [publishValues.gameId]);

  // ========== Render ==========

  const renderMainContent = () => {
    switch (pageState.phase) {
      case 'upload':
        return (
          <PackageDropzone onFileSelected={handleFileSelected} />
        );

      case 'uploading':
        return (
          <div style={{ textAlign: 'center', padding: '64px 0' }}>
            <Spin size="large" />
            <div style={{ marginTop: 16, color: '#8c8c8c' }}>
              正在上传并解析游戏包...
            </div>
          </div>
        );

      case 'inspect':
      case 'publishing':
        return (
          <Space direction="vertical" size="middle" style={{ width: '100%' }}>
            <PackageSummary result={pageState.result} />
            <Card title="发布信息" style={{ borderRadius: 16 }}>
              <PublishForm
                initialVersion={pageState.result.manifest.version}
                games={games}
                selectedGameId={publishValues.gameId}
                onChange={handlePublishFormChange}
              />
            </Card>
            <Card title="发布前确认" style={{ borderRadius: 16 }}>
              <ValidationChecklist
                validation={pageState.result.validation}
              />
            </Card>
          </Space>
        );

      case 'publish':
        return (
          <PublishSuccess
            result={pageState.result}
            gameName={selectedGame?.name}
            forceUpdate={publishValues.forceUpdate}
            onViewVersions={handleViewVersions}
            onPublishAnother={handleReset}
          />
        );

      case 'error':
        return (
          <Alert
            type="error"
            showIcon
            message="操作失败"
            description={pageState.message}
            action={
              <Button onClick={handleReset} icon={<ReloadOutlined />}>
                重新上传
              </Button>
            }
          />
        );
    }
  };

  const canPublish =
    pageState.phase === 'inspect' && !!publishValues.gameId && !gamesLoading;

  return (
    <div>
      <div style={{ marginBottom: 24 }}>
        <Title level={3} style={{ margin: 0 }}>
          智能上传发布台
        </Title>
        <Text type="secondary">
          上传 zip 包后自动识别 manifest、入口文件与资源清单，再确认发布
        </Text>
        <div style={{ marginTop: 8 }}>
          <Space>
            <Button
              size="small"
              icon={<ArrowLeftOutlined />}
              onClick={() => history.push('/dashboard')}
            >
              工作台
            </Button>
            <Button
              size="small"
              onClick={() => {
                if (publishValues.gameId) {
                  history.push(`/games/${publishValues.gameId}/versions`);
                }
              }}
              disabled={!publishValues.gameId}
            >
              版本列表
            </Button>
          </Space>
        </div>
      </div>

      <Row gutter={24}>
        {/* 左侧：步骤导航 */}
        <Col xs={24} sm={24} md={4}>
          <Card style={{ borderRadius: 16 }}>
            <StepNavigator current={currentStep} />
          </Card>
        </Col>

        {/* 中间：主工作区 */}
        <Col xs={24} sm={24} md={14}>
          {renderMainContent()}
        </Col>

        {/* 右侧：发布摘要 */}
        <Col xs={24} sm={24} md={6}>
          <PublishSidebar
            step={currentStep}
            inspectResult={
              pageState.phase === 'inspect' || pageState.phase === 'publishing'
                ? (pageState as any).result
                : pageState.phase === 'publish'
                  ? (pageState as any).inspectResult
                  : null
            }
            publishResult={
              pageState.phase === 'publish'
                ? pageState.result
                : null
            }
            selectedGame={selectedGame}
            selectedForceUpdate={publishValues.forceUpdate}
            canPublish={canPublish}
            onPublish={handlePublish}
            publishing={pageState.phase === 'publishing'}
          />
        </Col>
      </Row>
    </div>
  );
}
